package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// After kick-off: the captain confirms who played, which settles every fee once
class ConfirmGameTest extends GameApiTest {
    @Test
    void settlesEveryKindOfPlayer() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity played = player("Played", "10.00");
        UserEntity noShow = player("No Show", "10.00");
        UserEntity waitedAndPlayed = player("Waited Played", "10.00");
        UserEntity waited = player("Waited", "10.00");
        UserEntity withdrew = player("Withdrew", "10.00");
        UserEntity turnedUp = player("Turned Up", "12.00");
        register(game, withdrew);
        withdraw(game, withdrew);
        register(game, played);
        register(game, noShow);
        register(game, waitedAndPlayed);
        register(game, waited);
        kickOff(game);

        // Longer than maxPlayers, with a repeated id
        confirm(game, played, waitedAndPlayed, turnedUp, withdrew, played)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLAYED"))
                .andExpect(jsonPath("$.confirmedAt").value(notNullValue()))
                .andExpect(jsonPath("$.registeredCount").value(5))
                .andExpect(jsonPath("$.waitlist.length()").value(0))
                .andExpect(jsonPath("$.players[0].userId").value(played.getId()))
                .andExpect(jsonPath("$.players[0].attendance").value("PLAYED"))
                .andExpect(jsonPath("$.players[1].userId").value(noShow.getId()))
                .andExpect(jsonPath("$.players[1].attendance").value("NO_SHOW"))
                .andExpect(jsonPath("$.players[2:].attendance", contains("PLAYED", "PLAYED", "PLAYED")))
                .andExpect(jsonPath("$.feesCollected").value(45.0));

        assertBalance(played, "0.00");
        assertLedger(game, played, "GAME_FEE 10.00");
        assertBalance(noShow, "5.00");
        assertLedger(game, noShow, "GAME_FEE 10.00", "GAME_REFUND 5.00");
        assertBalance(waitedAndPlayed, "0.00");
        assertLedger(game, waitedAndPlayed, "GAME_FEE 10.00");
        assertBalance(waited, "10.00");
        assertLedger(game, waited, "GAME_FEE 10.00", "GAME_REFUND 10.00");
        assertBalance(turnedUp, "2.00");
        assertLedger(game, turnedUp, "GAME_FEE 10.00");
        assertBalance(withdrew, "0.00");
        assertLedger(game, withdrew, "GAME_FEE 10.00", "GAME_REFUND 10.00", "GAME_FEE 10.00");

        // Fees never touch the team fund
        assertThat(entityManager.find(TeamEntity.class, team.getId()).getFundBalance()).isEqualByComparingTo("0");
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(noShow)))
                .andExpect(jsonPath("$.myFeeStatus").value("FINAL"));
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(waited)))
                .andExpect(jsonPath("$.myStatus").value("NONE"))
                .andExpect(jsonPath("$.myFeeStatus").value("NONE"));
        perform(get("/api/user/games/history").with(asPlayer(waited)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void noShowKeepsTheOddCent() throws Exception {
        GameEntity game = upcomingGame(2, "12.55");
        UserEntity noShow = player("No Show", "12.55");
        register(game, noShow);
        kickOff(game);

        confirm(game).andExpect(status().isOk()).andExpect(jsonPath("$.feesCollected").value(6.28));

        assertBalance(noShow, "6.27");
        assertLedger(game, noShow, "GAME_FEE 12.55", "GAME_REFUND 6.27");
    }

    @Test
    void freeGameMovesNoMoney() throws Exception {
        GameEntity game = upcomingGame(2, "0.00");
        UserEntity noShow = player("No Show", "0.00");
        UserEntity turnedUp = player("Turned Up", "0.00");
        register(game, noShow).andExpect(status().isOk());
        kickOff(game);

        confirm(game, turnedUp).andExpect(status().isOk());

        assertLedger(game, noShow);
        assertLedger(game, turnedUp);
        perform(get("/api/games/{id}", game.getId()).with(asPlayer(turnedUp)))
                .andExpect(jsonPath("$.myFeeStatus").value("NONE"));
    }

    @Test
    void addedPlayersWhoCannotPayStopTheWholeConfirm() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity noShow = player("No Show", "10.00");
        UserEntity covered = player("Covered", "10.00");
        UserEntity short1 = player("Short 1", "9.99");
        UserEntity short2 = player("Short 2", "0.00");
        register(game, noShow);
        kickOff(game);

        confirm(game, short2, covered, short1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.userIds", contains(short1.getId().intValue(), short2.getId().intValue())));

        assertBalance(noShow, "0.00");
        assertLedger(game, noShow, "GAME_FEE 10.00");
        assertBalance(covered, "10.00");
        assertLedger(game, covered);
        assertBalance(short1, "9.99");
        perform(get("/api/games/{id}", game.getId()).with(asCaptain()))
                .andExpect(jsonPath("$.confirmedAt").value(nullValue()))
                .andExpect(jsonPath("$.registeredCount").value(1));
    }

    // Rows from before the wait list took fees
    @Test
    void oldUnpaidWaitListedPlayerPaysOnlyIfTheyPlayed() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity played = player("Played", "9.00");
        UserEntity waited = player("Waited", "4.00");
        waitlistWithoutFee(game, played, 1);
        waitlistWithoutFee(game, waited, 2);
        kickOff(game);

        confirm(game, played).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.userIds", contains(played.getId().intValue())));

        userRepository.addToBalance(played.getId(), BigDecimal.ONE);
        confirm(game, played).andExpect(status().isOk());
        assertBalance(played, "0.00");
        assertLedger(game, played, "GAME_FEE 10.00");
        assertBalance(waited, "4.00");
        assertLedger(game, waited);
    }

    @Test
    void confirmsOnlyOnce() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity noShow = player("No Show", "10.00");
        register(game, noShow);
        kickOff(game);
        confirm(game).andExpect(status().isOk());

        expectReason(confirm(game), "ALREADY_CONFIRMED");

        assertBalance(noShow, "5.00");
        assertLedger(game, noShow, "GAME_FEE 10.00", "GAME_REFUND 5.00");
    }

    @Test
    void refusesBeforeKickOffAndCancelledGames() throws Exception {
        GameEntity upcoming = upcomingGame(2, "10.00");
        expectReason(confirm(upcoming), "GAME_NOT_PLAYED");

        GameEntity cancelled = game(team, 2, "10.00", Instant.now().minus(Duration.ofHours(2)));
        cancelled.setStatus(GameStatus.CANCELLED);
        expectReason(confirm(cancelled), "GAME_NOT_PLAYED");
    }

    @Test
    void anotherTeamsGameIsNotFound() throws Exception {
        TeamEntity other = new TeamEntity();
        other.setName("Other team");
        other.setFundBalance(BigDecimal.ZERO);
        entityManager.persist(other);

        confirm(game(other, 2, "10.00", Instant.now().minus(Duration.ofHours(2)))).andExpect(status().isNotFound());
    }

    @Test
    void nonCaptainsAreRefused() throws Exception {
        GameEntity game = game(team, 2, "10.00", Instant.now().minus(Duration.ofHours(2)));
        UserEntity ana = player("Ana", "10.00");

        perform(post("/api/captain/games/{id}/confirm", game.getId()).with(asPlayer(ana))
                .contentType(MediaType.APPLICATION_JSON).content("{\"playedUserIds\":[]}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"playedUserIds\":null}", "{\"playedUserIds\":[null]}",
            "{\"playedUserIds\":[-1]}"})
    void refusesABadList(String body) throws Exception {
        GameEntity game = game(team, 2, "10.00", Instant.now().minus(Duration.ofHours(2)));

        confirmBody(game, body).andExpect(status().isBadRequest());
    }

    @Test
    void listsPlayedGamesNewestFirst() throws Exception {
        GameEntity older = game(team, 2, "10.00", Instant.now().minus(Duration.ofDays(2)));
        GameEntity newer = game(team, 2, "10.00", Instant.now().minus(Duration.ofDays(1)));
        upcomingGame(2, "10.00");
        game(team, 2, "10.00", Instant.now().minus(Duration.ofDays(3))).setStatus(GameStatus.CANCELLED);
        confirm(older).andExpect(status().isOk());

        perform(get("/api/games?status=PLAYED").with(asPlayer(player("Ana", "0.00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(newer.getId().intValue(), older.getId().intValue())))
                .andExpect(jsonPath("$[0].status").value("PLAYED"))
                .andExpect(jsonPath("$[0].confirmedAt").value(nullValue()))
                .andExpect(jsonPath("$[1].confirmedAt").value(notNullValue()));
        perform(get("/api/games?status=OTHER").with(asCaptain())).andExpect(status().isBadRequest());
    }

    @Test
    void listsAtMostFiftyPlayedGames() throws Exception {
        for (int i = 1; i <= 51; i++) {
            game(team, 2, "10.00", Instant.now().minus(Duration.ofDays(i)));
        }

        perform(get("/api/games?status=PLAYED").with(asCaptain())).andExpect(jsonPath("$.length()").value(50));
    }

    @Test
    void historyShowsNoShowsAndFeeStatus() throws Exception {
        UserEntity ana = player("Ana", "40.00");
        GameEntity missed = upcomingGame(2, "12.55");
        GameEntity unconfirmed = upcomingGame(2, "10.00");
        GameEntity played = upcomingGame(2, "10.00");
        // Kicked off one after the other, so the last one is the newest
        for (GameEntity game : new GameEntity[]{missed, unconfirmed, played}) {
            register(game, ana).andExpect(status().isOk());
            kickOff(game);
        }
        confirm(missed).andExpect(status().isOk());
        confirm(played, ana).andExpect(status().isOk());

        perform(get("/api/user/games/history").with(asPlayer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].outcome", contains("PLAYED", "PLAYED", "NO_SHOW")))
                .andExpect(jsonPath("$.content[*].feeStatus", contains("FINAL", "PENDING", "FINAL")))
                .andExpect(jsonPath("$.content[*].charged", contains(10.0, 10.0, 6.28)))
                .andExpect(jsonPath("$.playedCount").value(2))
                .andExpect(jsonPath("$.totalCharged").value(26.28));
        perform(get("/api/user/games/history").with(asCaptain()))
                .andExpect(jsonPath("$.playedCount").value(0))
                .andExpect(jsonPath("$.totalCharged").value(0.0));
    }

    private static void expectReason(ResultActions result, String reason) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value(reason));
    }
}
