package com.mikey.gongsoccer.modules.ledger.controller;

import com.jayway.jsonpath.JsonPath;
import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExpenseTest extends GameApiTest {
    @Autowired
    private TeamRepository teamRepository;

    private UserEntity sam;

    @BeforeEach
    void fundAndPlayer() {
        team.setFundBalance(new BigDecimal("500.00"));
        sam = player("Sam Patel", "45.00");
    }

    @Test
    void anExpenseLowersOnlyTheFundAndIsListedAsMoneyOut() throws Exception {
        LocalDate spentOn = LocalDate.now(GameTime.TEAM_ZONE).minusDays(2);
        long id = idOf(expense("{\"type\":\"PITCH_FEE\",\"amount\":60.5,\"spentOn\":\"" + spentOn
                + "\",\"note\":\"  Beaton Park \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PITCH_FEE"))
                .andExpect(jsonPath("$.amount").value(60.5))
                .andExpect(jsonPath("$.spentOn").value(spentOn.toString()))
                .andExpect(jsonPath("$.note").value("Beaton Park"))
                .andExpect(jsonPath("$.fundBalance").value(439.5)));
        assertFund("439.50");
        assertBalance(sam, "45.00");

        moneyOut()
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].kind").value("PITCH_FEE"))
                .andExpect(jsonPath("$.content[0].expenseId").value(id))
                .andExpect(jsonPath("$.content[0].paybackId").value(nullValue()))
                .andExpect(jsonPath("$.content[0].playerName").value(nullValue()))
                .andExpect(jsonPath("$.content[0].date").value(spentOn.toString()))
                .andExpect(jsonPath("$.content[0].note").value("Beaton Park"));
    }

    @Test
    void theDateAndNoteCanBeLeftOutAndTheWholeFundSpent() throws Exception {
        expense("{\"type\":\"EQUIPMENT\",\"amount\":500,\"note\":\" \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.spentOn").value(LocalDate.now(GameTime.TEAM_ZONE).toString()))
                .andExpect(jsonPath("$.note").value(nullValue()))
                .andExpect(jsonPath("$.fundBalance").value(0.0));
        moneyOut().andExpect(jsonPath("$.content[*].kind").value(contains("EQUIPMENT")));
    }

    @Test
    void moreThanTheFundIsRefused() throws Exception {
        expense("{\"type\":\"EQUIPMENT\",\"amount\":500.01}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("FUND_TOO_LOW"));
        assertNothingChanged();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"amount\":5}", "{\"type\":\"LUNCH\",\"amount\":5}", "{\"type\":\"PITCH_FEE\"}",
            "{\"type\":\"PITCH_FEE\",\"amount\":0}", "{\"type\":\"PITCH_FEE\",\"amount\":-5}",
            "{\"type\":\"PITCH_FEE\",\"amount\":1.001}",
            "{\"type\":\"PITCH_FEE\",\"amount\":5,\"spentOn\":\"2999-01-01\"}"})
    void invalidRequestsAreRefused(String body) throws Exception {
        expense(body).andExpect(status().isBadRequest());
        assertNothingChanged();
    }

    @Test
    void theNoteHasALimit() throws Exception {
        expense("{\"type\":\"EQUIPMENT\",\"amount\":5,\"note\":\"" + "x".repeat(101) + "\"}")
                .andExpect(status().isBadRequest());
        assertNothingChanged();
    }

    @Test
    void deletingPutsTheMoneyBackOnce() throws Exception {
        long id = idOf(expense("{\"type\":\"EQUIPMENT\",\"amount\":75}"));
        perform(delete("/api/captain/expenses/{id}", id).with(asCaptain()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fundBalance").value(500.0));
        perform(delete("/api/captain/expenses/{id}", id).with(asCaptain())).andExpect(status().isNotFound());
        assertNothingChanged();
    }

    @Test
    void paybacksAndExpensesAreDeletedInTheirOwnPlace() throws Exception {
        long expenseId = idOf(expense("{\"type\":\"EQUIPMENT\",\"amount\":75}"));
        long paybackId = idOf(perform(post("/api/captain/team/players/{id}/paybacks", sam.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":20}")));
        perform(delete("/api/captain/expenses/{id}", paybackId).with(asCaptain())).andExpect(status().isNotFound());
        perform(delete("/api/captain/paybacks/{id}", expenseId).with(asCaptain())).andExpect(status().isNotFound());
        assertFund("405.00");
        assertBalance(sam, "25.00");
        moneyOut().andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void onlyTheTeamsCaptain() throws Exception {
        long id = idOf(expense("{\"type\":\"EQUIPMENT\",\"amount\":75}"));
        UserEntity otherCaptain = createMember(createTeam("Other team"), "ROLE_CAPTAIN", "Olive Other");
        perform(delete("/api/captain/expenses/{id}", id).with(asCaptain(otherCaptain))).andExpect(status().isNotFound());
        perform(delete("/api/captain/expenses/{id}", id).with(asPlayer(sam))).andExpect(status().isForbidden());
        perform(post("/api/captain/expenses").with(asPlayer(sam)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EQUIPMENT\",\"amount\":5}")).andExpect(status().isForbidden());
        assertFund("425.00");
    }

    private ResultActions expense(String body) throws Exception {
        return perform(post("/api/captain/expenses").with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions moneyOut() throws Exception {
        return perform(get("/api/captain/transactions?type=MONEY_OUT").with(asCaptain())).andExpect(status().isOk());
    }

    private static long idOf(ResultActions created) throws Exception {
        String body = created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void assertFund(String expected) {
        assertThat(teamRepository.findFundBalance(team.getId())).isEqualByComparingTo(expected);
    }

    private void assertNothingChanged() throws Exception {
        assertFund("500.00");
        moneyOut().andExpect(jsonPath("$.totalElements").value(0));
    }
}
