package com.mikey.gongsoccer.modules.ledger.controller;

import com.jayway.jsonpath.JsonPath;
import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FinanceSummaryTest extends GameApiTest {
    private UserEntity sam;
    private UserEntity kai;

    @BeforeEach
    void fundAndPlayers() {
        team.setFundBalance(new BigDecimal("100.00"));
        sam = player("Sam Patel", "50.00");
        kai = player("Kai Ito", "30.00");
    }

    @Test
    void aTeamWithoutMoneyIsAllZeros() throws Exception {
        TeamEntity newTeam = createTeam("New team");
        UserEntity newCaptain = createMember(newTeam, "ROLE_CAPTAIN", "Nia New");
        perform(get("/api/captain/finance").with(asCaptain(newCaptain))).andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(newTeam.getId()))
                .andExpect(jsonPath("$.fundBalance").value(0.0))
                .andExpect(jsonPath("$.playersCredit").value(0.0))
                .andExpect(jsonPath("$.teamCredit").value(0.0))
                .andExpect(jsonPath("$.totalTopUps").value(0))
                .andExpect(jsonPath("$.totalSpent").value(0));
    }

    @Test
    void feesOnHoldStayPlayersCreditUntilTheGameIsConfirmed() throws Exception {
        assertCredit(80.0, 20.0);
        GameEntity game = upcomingGame(5, "10.00");
        register(game, sam);
        register(game, kai);
        assertCredit(80.0, 20.0);

        // Sam pays 10, Kai gets half back: 15 of the players' credit became the team's
        kickOff(game);
        confirm(game, sam).andExpect(status().isOk());
        assertCredit(65.0, 35.0);
    }

    @Test
    void topUpsAndMoneyOutAreAddedUpAndDeletedOnesLeftOut() throws Exception {
        approveTopUp(sam, "40.00");
        long deleted = expense("7.00", LocalDate.now(GameTime.TEAM_ZONE));
        perform(delete("/api/captain/expenses/{id}", deleted).with(asCaptain())).andExpect(status().isOk());
        expense("60.00", LocalDate.now(GameTime.TEAM_ZONE).withDayOfMonth(1).minusDays(1));
        expense("5.50", LocalDate.now(GameTime.TEAM_ZONE).withDayOfMonth(1));
        perform(post("/api/captain/team/players/{id}/paybacks", kai.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10}")).andExpect(status().isCreated());

        // Fund: 100 + 40 - 60 - 5.50 - 10. Players: 50 + 40 and 30 - 10.
        summary()
                .andExpect(jsonPath("$.totalTopUps").value(40.0))
                .andExpect(jsonPath("$.topUpsThisMonth").value(40.0))
                .andExpect(jsonPath("$.totalSpent").value(75.5))
                .andExpect(jsonPath("$.spentThisMonth").value(15.5))
                .andExpect(jsonPath("$.fundBalance").value(64.5))
                .andExpect(jsonPath("$.playersCredit").value(110.0))
                .andExpect(jsonPath("$.teamCredit").value(-45.5));
    }

    @Test
    void anotherTeamsMoneyIsNotCounted() throws Exception {
        TeamEntity other = createTeam("Other team");
        UserEntity olive = createMember(other, "ROLE_PLAYER", "Olive Other");
        olive.setBalance(new BigDecimal("999.00"));
        assertCredit(80.0, 20.0);
    }

    @Test
    void onlyACaptain() throws Exception {
        perform(get("/api/captain/finance").with(asPlayer(sam))).andExpect(status().isForbidden());
    }

    private ResultActions summary() throws Exception {
        return perform(get("/api/captain/finance").with(asCaptain())).andExpect(status().isOk());
    }

    private void assertCredit(double players, double teams) throws Exception {
        summary().andExpect(jsonPath("$.playersCredit").value(players)).andExpect(jsonPath("$.teamCredit").value(teams));
    }

    private void approveTopUp(UserEntity user, String amount) throws Exception {
        TopUpRequestEntity request = new TopUpRequestEntity();
        request.setUserEntity(user);
        request.setAmount(new BigDecimal(amount));
        request.setStatus(TopUpStatus.PENDING);
        entityManager.persist(request);
        entityManager.flush();
        perform(post("/api/captain/top-ups/{id}/approve", request.getId()).with(asCaptain())).andExpect(status().isOk());
    }

    private long expense(String amount, LocalDate spentOn) throws Exception {
        String body = perform(post("/api/captain/expenses").with(asCaptain()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"PITCH_FEE\",\"amount\":" + amount + ",\"spentOn\":\"" + spentOn + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
