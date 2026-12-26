package com.mikey.gongsoccer.modules.ledger.controller;

import com.jayway.jsonpath.JsonPath;
import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.entity.UserProfileEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaybackTest extends GameApiTest {
    @Autowired
    private TeamRepository teamRepository;

    private UserEntity sam;

    @BeforeEach
    void fundAndPlayer() {
        team.setFundBalance(new BigDecimal("500.00"));
        sam = player("Sam Patel", "45.00");
    }

    @Test
    void loweringTheBalanceAndTheFundTogether() throws Exception {
        LocalDate yesterday = LocalDate.now(GameTime.TEAM_ZONE).minusDays(1);
        payBack(sam, "{\"amount\":20.5,\"paidOn\":\"" + yesterday + "\",\"note\":\"  Bank transfer \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.userId").value(sam.getId()))
                .andExpect(jsonPath("$.amount").value(20.5))
                .andExpect(jsonPath("$.paidOn").value(yesterday.toString()))
                .andExpect(jsonPath("$.note").value("Bank transfer"))
                .andExpect(jsonPath("$.balance").value(24.5))
                .andExpect(jsonPath("$.fundBalance").value(479.5));

        assertBalance(sam, "24.50");
        assertFund("479.50");
        TransactionEntity row = paybacks(sam).getFirst();
        assertThat(row.getAmount()).isEqualByComparingTo("20.50");
        assertThat(row.getTeamEntity().getId()).isEqualTo(team.getId());
        assertThat(row.getRecordedBy().getId()).isEqualTo(captain.getId());
        assertThat(row.getDeletedAt()).isNull();
    }

    @Test
    void theWholeBalanceWithTheDateAndNoteLeftOut() throws Exception {
        payBack(sam, "{\"amount\":45,\"note\":\" \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paidOn").value(LocalDate.now(GameTime.TEAM_ZONE).toString()))
                .andExpect(jsonPath("$.note").value(nullValue()))
                .andExpect(jsonPath("$.balance").value(0.0));
        assertBalance(sam, "0.00");
    }

    @Test
    void aCaptainCanPayThemselvesBack() throws Exception {
        entityManager.merge(captain).setBalance(new BigDecimal("30.00"));
        payBack(captain, "{\"amount\":30}").andExpect(status().isCreated());
        assertBalance(captain, "0.00");
        assertFund("470.00");
    }

    @Test
    void moreThanTheBalanceIsRefused() throws Exception {
        payBack(sam, "{\"amount\":45.01}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("BALANCE_TOO_LOW"));
        assertNothingChanged();
    }

    @Test
    void aHeldFeeCannotBePaidBack() throws Exception {
        GameEntity game = upcomingGame(5, "10.00");
        register(game, sam).andExpect(status().isOk());
        payBack(sam, "{\"amount\":45}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("BALANCE_TOO_LOW"));
        assertBalance(sam, "35.00");
        assertThat(paybacks(sam)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"amount\":0}", "{\"amount\":-5}", "{\"amount\":1.001}", "{\"amount\":12345678901}",
            "{\"amount\":\"abc\"}", "{\"amount\":5,\"paidOn\":\"not a date\"}", "{\"amount\":5,\"paidOn\":\"2999-01-01\"}"})
    void invalidRequestsAreRefused(String body) throws Exception {
        payBack(sam, body).andExpect(status().isBadRequest());
        assertNothingChanged();
    }

    @Test
    void theNoteHasALimit() throws Exception {
        payBack(sam, "{\"amount\":5,\"note\":\"" + "x".repeat(101) + "\"}").andExpect(status().isBadRequest());
        assertNothingChanged();
        payBack(sam, "{\"amount\":5,\"note\":\"" + "x".repeat(100) + "\"}").andExpect(status().isCreated());
    }

    @Test
    void deletingPutsBothAmountsBackOnce() throws Exception {
        long id = recordFor(sam, "45");
        deletePayback(id, captain)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(sam.getId()))
                .andExpect(jsonPath("$.balance").value(45.0))
                .andExpect(jsonPath("$.fundBalance").value(500.0));
        deletePayback(id, captain).andExpect(status().isNotFound());

        assertBalance(sam, "45.00");
        assertFund("500.00");
        TransactionEntity row = paybacks(sam).getFirst();
        assertThat(row.getDeletedAt()).isNotNull();
        assertThat(row.getDeletedBy().getId()).isEqualTo(captain.getId());
    }

    @Test
    void deletingWorksAfterThePlayerLeft() throws Exception {
        long id = recordFor(sam, "45");
        entityManager.createQuery("delete from TeamMembershipEntity m where m.userEntity.id = :id")
                .setParameter("id", sam.getId()).executeUpdate();
        deletePayback(id, captain).andExpect(status().isOk());
        assertBalance(sam, "45.00");
    }

    @Test
    void onlyPaybacksCanBeDeletedHere() throws Exception {
        register(upcomingGame(5, "10.00"), sam).andExpect(status().isOk());
        Long feeRow = entityManager.createQuery(
                        "select t.id from TransactionEntity t where t.userEntity.id = :id", Long.class)
                .setParameter("id", sam.getId()).getSingleResult();
        deletePayback(feeRow, captain).andExpect(status().isNotFound());
        assertBalance(sam, "35.00");
    }

    @Test
    void anotherTeamsPlayersAndPaybacksAreNotFound() throws Exception {
        long id = recordFor(sam, "5");
        TeamEntity otherTeam = createTeam("Other team");
        UserEntity otherCaptain = createMember(otherTeam, "ROLE_CAPTAIN", "Olive Other");

        perform(get("/api/captain/team/players/{id}", sam.getId()).with(asCaptain(otherCaptain)))
                .andExpect(status().isNotFound());
        perform(post("/api/captain/team/players/{id}/paybacks", sam.getId()).with(asCaptain(otherCaptain))
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":5}")).andExpect(status().isNotFound());
        deletePayback(id, otherCaptain).andExpect(status().isNotFound());
        assertBalance(sam, "40.00");
        assertFund("495.00");
    }

    @Test
    void theFundMustCoverIt() throws Exception {
        entityManager.merge(team).setFundBalance(new BigDecimal("10.00"));
        payBack(sam, "{\"amount\":45}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("FUND_TOO_LOW"));
        assertFund("10.00");
        assertThat(paybacks(sam)).isEmpty();
    }

    @Test
    void playersAreForbidden() throws Exception {
        perform(get("/api/captain/team/players/{id}", sam.getId()).with(asPlayer(sam))).andExpect(status().isForbidden());
        perform(post("/api/captain/team/players/{id}/paybacks", sam.getId()).with(asPlayer(sam))
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":5}")).andExpect(status().isForbidden());
        perform(delete("/api/captain/paybacks/1").with(asPlayer(sam))).andExpect(status().isForbidden());
        assertNothingChanged();
    }

    @Test
    void memberDetailsIncludeContactDetailsAndHeldFees() throws Exception {
        entityManager.flush();
        UserProfileEntity profile = entityManager.find(UserProfileEntity.class, sam.getId());
        profile.setPhone("0400000017");
        profile.setDateOfBirth(LocalDate.of(1993, 9, 30));
        register(upcomingGame(5, "10.00"), sam).andExpect(status().isOk());

        details(sam).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(sam.getId()))
                .andExpect(jsonPath("$.email").value(sam.getEmail()))
                .andExpect(jsonPath("$.fullName").value("Sam Patel"))
                .andExpect(jsonPath("$.phone").value("0400000017"))
                .andExpect(jsonPath("$.dateOfBirth").value("1993-09-30"))
                .andExpect(jsonPath("$.balance").value(35.0))
                .andExpect(jsonPath("$.heldAmount").value(10.0))
                .andExpect(jsonPath("$.role").value("PLAYER"));

        String row = "$[?(@.userId == " + sam.getId() + ")]";
        perform(get("/api/captain/team/players").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(row + ".heldAmount").value(10.0))
                .andExpect(jsonPath("$[*].phone").doesNotExist())
                .andExpect(jsonPath("$[*].dateOfBirth").doesNotExist());
    }

    @Test
    void feesStopBeingHeldOnceSettledOrRefunded() throws Exception {
        GameEntity played = upcomingGame(5, "10.00");
        GameEntity left = upcomingGame(5, "10.00");
        register(played, sam);
        register(left, sam);
        details(sam).andExpect(jsonPath("$.heldAmount").value(20.0));
        withdraw(left, sam).andExpect(status().isOk());
        details(sam).andExpect(jsonPath("$.heldAmount").value(10.0));
        kickOff(played);
        confirm(played, sam).andExpect(status().isOk());
        details(sam).andExpect(jsonPath("$.heldAmount").value(0)).andExpect(jsonPath("$.balance").value(35.0));
    }

    @Test
    void aMemberWithoutAProfileHasEmptyDetails() throws Exception {
        UserEntity noProfile = player(null, "0.00");
        details(noProfile).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value(nullValue()))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.dateOfBirth").value(nullValue()))
                .andExpect(jsonPath("$.heldAmount").value(0));
    }

    private ResultActions details(UserEntity user) throws Exception {
        return perform(get("/api/captain/team/players/{id}", user.getId()).with(asCaptain()));
    }

    private ResultActions payBack(UserEntity user, String body) throws Exception {
        return perform(post("/api/captain/team/players/{id}/paybacks", user.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions deletePayback(long id, UserEntity by) throws Exception {
        return perform(delete("/api/captain/paybacks/{id}", id).with(asCaptain(by)));
    }

    private long recordFor(UserEntity user, String amount) throws Exception {
        String body = payBack(user, "{\"amount\":" + amount + "}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void assertFund(String expected) {
        assertThat(teamRepository.findFundBalance(team.getId())).isEqualByComparingTo(expected);
    }

    private void assertNothingChanged() {
        assertBalance(sam, "45.00");
        assertFund("500.00");
        assertThat(paybacks(sam)).isEmpty();
    }

    private List<TransactionEntity> paybacks(UserEntity user) {
        return entityManager.createQuery("""
                        select t from TransactionEntity t where t.userEntity.id = :id and t.type = :type order by t.id
                        """, TransactionEntity.class)
                .setParameter("id", user.getId()).setParameter("type", TransactionType.PLAYER_PAYBACK).getResultList();
    }
}
