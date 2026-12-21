package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Before kick-off: the fee is held from joining a game or its wait list, and comes back in full
class GameFeeTest extends GameApiTest {
    @Test
    void registeringHoldsTheFee() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity ana = player("Ana", "10.00");

        register(game, ana).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTERED"))
                .andExpect(jsonPath("$.balance").value(0.0));

        assertBalance(ana, "0.00");
        assertLedger(game, ana, "GAME_FEE 10.00");
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(ana)))
                .andExpect(jsonPath("$.myFeeStatus").value("PENDING"))
                .andExpect(jsonPath("$.confirmedAt").value(nullValue()))
                .andExpect(jsonPath("$.players[0].attendance").value(nullValue()));
        perform(get("/api/games").with(asPlayer(ana)))
                .andExpect(jsonPath("$[0].myFeeStatus").value("PENDING"))
                .andExpect(jsonPath("$[0].confirmedAt").value(nullValue()));
        perform(get("/api/games").with(asCaptain()))
                .andExpect(jsonPath("$[0].myFeeStatus").value("NONE"));
    }

    @Test
    void registeringNeedsTheFee() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity ana = player("Ana", "9.99");

        expectInsufficientBalance(register(game, ana));

        assertBalance(ana, "9.99");
        assertLedger(game, ana);
    }

    @Test
    void joiningTheWaitListHoldsTheFee() throws Exception {
        GameEntity game = fullGame("10.00");
        UserEntity kai = player("Kai", "15.00");

        register(game, kai).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.position").value(1))
                .andExpect(jsonPath("$.balance").value(5.0));

        assertBalance(kai, "5.00");
        assertLedger(game, kai, "GAME_FEE 10.00");
        // feesCollected leaves the wait list out
        perform(get("/api/games/{id}", game.getId()).with(asCaptain()))
                .andExpect(jsonPath("$.feesCollected").value(20.0));
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(kai)))
                .andExpect(jsonPath("$.myFeeStatus").value("PENDING"));
    }

    @Test
    void joiningTheWaitListNeedsTheFee() throws Exception {
        GameEntity game = fullGame("10.00");
        UserEntity kai = player("Kai", "9.99");

        expectInsufficientBalance(register(game, kai));

        assertBalance(kai, "9.99");
        assertLedger(game, kai);
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(kai)))
                .andExpect(jsonPath("$.myStatus").value("NONE"))
                .andExpect(jsonPath("$.waitlistCount").value(0));
    }

    @Test
    void withdrawingRefundsAndPromotesWithoutASecondCharge() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity ana = player("Ana", "10.00");
        UserEntity ben = player("Ben", "10.00");
        UserEntity kai = player("Kai", "10.00");
        register(game, ana);
        register(game, ben);
        register(game, kai);

        withdraw(game, ana).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(10.0));

        assertBalance(ana, "10.00");
        assertLedger(game, ana, "GAME_FEE 10.00", "GAME_REFUND 10.00");
        assertBalance(kai, "0.00");
        assertLedger(game, kai, "GAME_FEE 10.00");
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(kai)))
                .andExpect(jsonPath("$.myStatus").value("REGISTERED"))
                .andExpect(jsonPath("$.myFeeStatus").value("PENDING"));
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(ana)))
                .andExpect(jsonPath("$.myStatus").value("WITHDRAWN"))
                .andExpect(jsonPath("$.myFeeStatus").value("NONE"));

        // Registering again takes the fee again
        withdraw(game, kai);
        register(game, ana).andExpect(jsonPath("$.status").value("REGISTERED"));
        assertLedger(game, ana, "GAME_FEE 10.00", "GAME_REFUND 10.00", "GAME_FEE 10.00");
    }

    @Test
    void leavingTheWaitListRefunds() throws Exception {
        GameEntity game = fullGame("10.00");
        UserEntity kai = player("Kai", "10.00");
        register(game, kai);

        withdraw(game, kai).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(10.0));

        assertBalance(kai, "10.00");
        assertLedger(game, kai, "GAME_FEE 10.00", "GAME_REFUND 10.00");
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(kai)))
                .andExpect(jsonPath("$.myStatus").value("NONE"));
    }

    @Test
    void cancellingRefundsRegisteredAndWaitListed() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity ana = player("Ana", "10.00");
        UserEntity ben = player("Ben", "10.00");
        UserEntity kai = player("Kai", "10.00");
        UserEntity old = player("Old", "3.00");
        register(game, ana);
        register(game, ben);
        register(game, kai);
        waitlistWithoutFee(game, old, 9);

        perform(post("/api/captain/games/{id}/cancel", game.getId()).with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.waitlistCount").value(0))
                .andExpect(jsonPath("$.feesCollected").value(0.0));

        for (UserEntity user : new UserEntity[]{ana, ben, kai}) {
            assertBalance(user, "10.00");
            assertLedger(game, user, "GAME_FEE 10.00", "GAME_REFUND 10.00");
        }
        // Paid nothing, so nothing comes back
        assertBalance(old, "3.00");
        assertLedger(game, old);
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(kai)))
                .andExpect(jsonPath("$.myStatus").value("NONE"));
        perform(get("/api/user/games/history").with(asPlayer(ana)))
                .andExpect(jsonPath("$.content[0].outcome").value("CANCELLED"))
                .andExpect(jsonPath("$.content[0].feeStatus").value("NONE"))
                .andExpect(jsonPath("$.totalCharged").value(0.0));
    }

    @Test
    void changingMaxPlayersMovesPlayersButNoMoney() throws Exception {
        GameEntity game = upcomingGame(3, "10.00");
        UserEntity ana = player("Ana", "10.00");
        UserEntity ben = player("Ben", "10.00");
        UserEntity cal = player("Cal", "10.00");
        register(game, ana);
        register(game, ben);
        register(game, cal);

        edit(game, 2, "10.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredCount").value(2))
                .andExpect(jsonPath("$.waitlist[0].userId").value(cal.getId()))
                .andExpect(jsonPath("$.feesCollected").value(20.0));
        assertBalance(cal, "0.00");
        assertLedger(game, cal, "GAME_FEE 10.00");
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(cal)))
                .andExpect(jsonPath("$.myFeeStatus").value("PENDING"));

        edit(game, 3, "10.00").andExpect(status().isOk()).andExpect(jsonPath("$.registeredCount").value(3));
        assertBalance(cal, "0.00");
        assertLedger(game, cal, "GAME_FEE 10.00");
    }

    @Test
    void feeIsLockedWhileAnyoneIsRegisteredOrWaiting() throws Exception {
        GameEntity registered = upcomingGame(2, "10.00");
        UserEntity ana = player("Ana", "20.00");
        register(registered, ana);
        expectFeeLocked(edit(registered, 2, "12.00"));
        edit(registered, 2, "10.00").andExpect(status().isOk());
        withdraw(registered, ana);
        edit(registered, 2, "12.00").andExpect(status().isOk());

        GameEntity onlyWaiting = upcomingGame(2, "10.00");
        waitlistWithoutFee(onlyWaiting, player("Kai", "0.00"), 1);
        expectFeeLocked(edit(onlyWaiting, 2, "12.00"));
    }

    // Rows from before the wait list took fees
    @Test
    void oldUnpaidWaitListedPlayerPaysOnMovingUpOnlyIfCovered() throws Exception {
        GameEntity game = fullGame("10.00");
        UserEntity poor = player("Poor", "9.99");
        UserEntity covered = player("Covered", "10.00");
        waitlistWithoutFee(game, poor, 1);
        waitlistWithoutFee(game, covered, 2);

        edit(game, 4, "10.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredCount").value(3))
                .andExpect(jsonPath("$.waitlistCount").value(1))
                .andExpect(jsonPath("$.waitlist[0].userId").value(poor.getId()));

        assertBalance(poor, "9.99");
        assertLedger(game, poor);
        assertBalance(covered, "0.00");
        assertLedger(game, covered, "GAME_FEE 10.00");

        withdraw(game, poor).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(9.99));
        assertLedger(game, poor);
    }

    private GameEntity fullGame(String fee) throws Exception {
        GameEntity game = upcomingGame(2, fee);
        register(game, player("First", fee)).andExpect(status().isOk());
        register(game, player("Second", fee)).andExpect(status().isOk());
        return game;
    }

    private ResultActions edit(GameEntity game, int maxPlayers, String fee) throws Exception {
        return perform(put("/api/captain/games/{id}", game.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"startsAt":"%s","location":"Beaton Park","maxPlayers":%d,"fee":%s}
                        """.formatted(game.getStartsAt(), maxPlayers, fee)));
    }

    private static void expectInsufficientBalance(ResultActions result) throws Exception {
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.userIds").doesNotExist());
    }

    private static void expectFeeLocked(ResultActions result) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("FEE_LOCKED"));
    }
}
