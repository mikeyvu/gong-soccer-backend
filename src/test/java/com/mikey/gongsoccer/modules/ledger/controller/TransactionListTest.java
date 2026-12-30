package com.mikey.gongsoccer.modules.ledger.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.service.TopUpLedgerBackfill;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransactionListTest extends GameApiTest {
    @Autowired
    private TopUpLedgerBackfill backfill;

    private UserEntity sam;
    private UserEntity kai;

    @BeforeEach
    void fundAndPlayers() {
        team.setFundBalance(new BigDecimal("500.00"));
        sam = player("Sam Patel", "100.00");
        kai = player("Kai Ito", "100.00");
    }

    @Test
    void anApprovedTopUpIsMoneyInAndARejectedOneIsNot() throws Exception {
        Long approved = topUp(sam, "50.00", TopUpStatus.PENDING, null);
        Long rejected = topUp(sam, "70.00", TopUpStatus.PENDING, null);
        topUp(sam, "90.00", TopUpStatus.PENDING, null);
        perform(post("/api/captain/top-ups/{id}/approve", approved).with(asCaptain())).andExpect(status().isOk());
        perform(post("/api/captain/top-ups/{id}/reject", rejected).with(asCaptain())).andExpect(status().isOk());

        list("type=MONEY_IN")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].kind").value("TOP_UP"))
                .andExpect(jsonPath("$.content[0].amount").value(50.0))
                .andExpect(jsonPath("$.content[0].playerName").value("Sam Patel"))
                .andExpect(jsonPath("$.content[0].date").value(LocalDate.now(GameTime.TEAM_ZONE).toString()))
                .andExpect(jsonPath("$.content[0].location").value(nullValue()))
                .andExpect(jsonPath("$.content[0].paybackId").value(nullValue()))
                .andExpect(jsonPath("$.content[0].people").value(empty()));
    }

    @Test
    void aPaybackIsMoneyOutUntilItIsDeleted() throws Exception {
        LocalDate paidOn = LocalDate.now(GameTime.TEAM_ZONE).minusDays(3);
        perform(post("/api/captain/team/players/{id}/paybacks", sam.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":20,\"note\":\"Bank transfer\",\"paidOn\":\"" + paidOn + "\"}"))
                .andExpect(status().isCreated());
        Long id = entityManager.createQuery("select t.id from TransactionEntity t where t.userEntity.id = :id", Long.class)
                .setParameter("id", sam.getId()).getSingleResult();

        list("type=MONEY_OUT")
                .andExpect(jsonPath("$.content[0].kind").value("PLAYER_PAYBACK"))
                .andExpect(jsonPath("$.content[0].paybackId").value(id))
                .andExpect(jsonPath("$.content[0].date").value(paidOn.toString()))
                .andExpect(jsonPath("$.content[0].note").value("Bank transfer"));
        // The day entered decides, not the day it was recorded
        list("from=" + paidOn + "&to=" + paidOn).andExpect(jsonPath("$.totalElements").value(1));
        list("from=" + paidOn.plusDays(1)).andExpect(jsonPath("$.totalElements").value(0));

        perform(delete("/api/captain/paybacks/{id}", id).with(asCaptain())).andExpect(status().isOk());
        list("").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void aConfirmedGameIsOneFeesEntryPlusItsRefunds() throws Exception {
        UserEntity waiting = player("Wes Wait", "100.00");
        GameEntity game = upcomingGame(2, "10.00");
        register(game, sam);
        register(game, kai);
        register(game, waiting);
        // Nothing is final until the captain confirms
        list("").andExpect(jsonPath("$.totalElements").value(0));
        kickOff(game);
        confirm(game, sam).andExpect(status().isOk());

        list("type=GAME_FEES")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("fees-" + game.getId()))
                .andExpect(jsonPath("$.content[0].amount").value(15.0))
                .andExpect(jsonPath("$.content[0].location").value("Beaton Park"))
                .andExpect(jsonPath("$.content[0].playerName").value(nullValue()))
                .andExpect(jsonPath("$.content[0].people[*].name").value(contains("Kai Ito", "Sam Patel")))
                .andExpect(jsonPath("$.content[0].people[*].amount").value(contains(5.0, 10.0)))
                .andExpect(jsonPath("$.content[0].people[*].noShow").value(contains(true, false)));
        list("type=REFUNDS&sort=OLDEST")
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.playerName == 'Kai Ito')].refundReason").value(contains("NO_SHOW")))
                .andExpect(jsonPath("$.content[?(@.playerName == 'Kai Ito')].amount").value(contains(5.0)))
                .andExpect(jsonPath("$.content[?(@.playerName == 'Wes Wait')].refundReason").value(contains("NO_SPOT")))
                .andExpect(jsonPath("$.content[?(@.playerName == 'Wes Wait')].amount").value(contains(10.0)));
    }

    @Test
    void aWithdrawalStaysAWithdrawalAfterTheGameIsConfirmed() throws Exception {
        GameEntity game = upcomingGame(5, "10.00");
        register(game, sam);
        withdraw(game, sam).andExpect(status().isOk());
        list("type=REFUNDS").andExpect(jsonPath("$.content[0].refundReason").value("WITHDREW"));
        // Back in, and this time a no-show
        register(game, sam);
        kickOff(game);
        confirm(game).andExpect(status().isOk());
        list("type=REFUNDS")
                .andExpect(jsonPath("$.content[*].refundReason").value(contains("NO_SHOW", "WITHDREW")))
                .andExpect(jsonPath("$.content[*].amount").value(contains(5.0, 10.0)));
    }

    @Test
    void aCancelledGameIsOneRefundApartFromEarlierWithdrawals() throws Exception {
        UserEntity left = player("Lee Left", "100.00");
        GameEntity game = upcomingGame(5, "10.00");
        register(game, sam);
        register(game, kai);
        register(game, left);
        withdraw(game, left);
        perform(post("/api/captain/games/{id}/cancel", game.getId()).with(asCaptain())).andExpect(status().isOk());

        list("type=REFUNDS")
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].refundReason").value("GAME_CANCELLED"))
                .andExpect(jsonPath("$.content[0].amount").value(20.0))
                .andExpect(jsonPath("$.content[0].people[*].name").value(contains("Kai Ito", "Sam Patel")))
                .andExpect(jsonPath("$.content[1].refundReason").value("WITHDREW"))
                .andExpect(jsonPath("$.content[1].playerName").value("Lee Left"));
        list("type=GAME_FEES").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void freeGamesAreLeftOut() throws Exception {
        GameEntity game = upcomingGame(5, "0.00");
        register(game, sam);
        kickOff(game);
        confirm(game, sam).andExpect(status().isOk());
        list("").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void sortingAndPaging() throws Exception {
        for (int day = 1; day <= 7; day++) {
            topUp(sam, day + ".00", TopUpStatus.APPROVED, Instant.parse("2026-11-0" + day + "T01:00:00Z"));
        }
        backfill();
        list("")
                .andExpect(jsonPath("$.content[*].amount").value(contains(7.0, 6.0, 5.0, 4.0, 3.0)))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.size").value(5));
        list("page=1").andExpect(jsonPath("$.content[*].amount").value(contains(2.0, 1.0)));
        list("sort=OLDEST&size=2").andExpect(jsonPath("$.content[*].amount").value(contains(1.0, 2.0)));
        list("page=9").andExpect(jsonPath("$.content").value(empty())).andExpect(jsonPath("$.totalElements").value(7));
    }

    @Test
    void daysAreTheTeamsDays() throws Exception {
        // 11:30 pm on 4 November and 12:30 am on 5 November in Sydney
        topUp(sam, "1.00", TopUpStatus.APPROVED, Instant.parse("2026-11-04T12:30:00Z"));
        topUp(sam, "2.00", TopUpStatus.APPROVED, Instant.parse("2026-11-04T13:30:00Z"));
        backfill();
        list("to=2026-11-04").andExpect(jsonPath("$.content[*].amount").value(contains(1.0)));
        list("from=2026-11-05").andExpect(jsonPath("$.content[*].amount").value(contains(2.0)));
    }

    @Test
    void theBackfillAddsEarlierTopUpsOnceAndMovesNoMoney() throws Exception {
        topUp(sam, "50.00", TopUpStatus.APPROVED, Instant.parse("2026-11-04T01:00:00Z"));
        topUp(sam, "60.00", TopUpStatus.REJECTED, Instant.parse("2026-11-04T01:00:00Z"));
        Long viaApi = topUp(sam, "5.00", TopUpStatus.PENDING, null);
        perform(post("/api/captain/top-ups/{id}/approve", viaApi).with(asCaptain())).andExpect(status().isOk());
        backfill();
        backfill();
        list("sort=OLDEST")
                .andExpect(jsonPath("$.content[*].amount").value(contains(50.0, 5.0)))
                .andExpect(jsonPath("$.content[0].date").value("2026-11-04"));
        assertBalance(sam, "105.00");
    }

    @Test
    void anotherTeamsMoneyIsNotShown() throws Exception {
        topUp(sam, "50.00", TopUpStatus.APPROVED, Instant.parse("2026-11-04T01:00:00Z"));
        backfill();
        TeamEntity otherTeam = createTeam("Other team");
        UserEntity otherCaptain = createMember(otherTeam, "ROLE_CAPTAIN", "Olive Other");
        perform(get("/api/captain/transactions").with(asCaptain(otherCaptain)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        perform(get("/api/captain/transactions").with(asPlayer(sam))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"type=LUNCH", "sort=UP", "from=yesterday", "from=2026-12-02&to=2026-12-01",
            "page=-1", "size=0", "size=51"})
    void invalidValuesAreRefused(String query) throws Exception {
        perform(get("/api/captain/transactions?" + query).with(asCaptain())).andExpect(status().isBadRequest());
    }

    @Test
    void aLongPageUsesTheSameNumberOfQueries() throws Exception {
        for (int i = 0; i < 3; i++) {
            GameEntity game = upcomingGame(5, "10.00");
            register(game, sam);
            register(game, kai);
            kickOff(game);
            confirm(game, sam);
        }
        // Hibernate only counts the team lookup; the list itself is plain SQL
        assertThat(countStatements(() -> perform(get("/api/captain/transactions?size=50").with(asCaptain()))
                .andExpect(jsonPath("$.totalElements").value(6)))).isLessThanOrEqualTo(2);
    }

    private ResultActions list(String query) throws Exception {
        return perform(get("/api/captain/transactions?" + query).with(asCaptain())).andExpect(status().isOk());
    }

    private void backfill() {
        entityManager.flush();
        backfill.run(null);
        entityManager.clear();
    }

    private Long topUp(UserEntity user, String amount, TopUpStatus status, Instant reviewedAt) {
        TopUpRequestEntity request = new TopUpRequestEntity();
        request.setUserEntity(entityManager.getReference(UserEntity.class, user.getId()));
        request.setAmount(new BigDecimal(amount));
        request.setStatus(status);
        if (reviewedAt != null) {
            request.setReviewedAt(reviewedAt);
            request.setReviewedBy(entityManager.getReference(UserEntity.class, captain.getId()));
        }
        entityManager.persist(request);
        return request.getId();
    }
}
