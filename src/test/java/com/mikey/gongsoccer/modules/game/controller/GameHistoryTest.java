package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// How many played each game, and the caller's own history with its all-time totals.
// The Game history screen's list is in PastGamesTest.
class GameHistoryTest extends GameApiTest {
    private static final String HISTORY = "/api/user/games/history";

    // ---- playedCount ----

    @Test
    void playedCountIsNullUntilConfirmedThenCountsWalkInsButNotNoShows() throws Exception {
        GameEntity game = upcomingGame(5, "10.00");
        UserEntity played = player("Played", "10.00");
        UserEntity noShow = player("No Show", "10.00");
        UserEntity walkIn = player("Walk In", "10.00");
        register(game, played);
        register(game, noShow);
        kickOff(game);

        // Sent as null, not left out
        detail(game, played).andExpect(jsonPath("$", hasKey("playedCount")))
                .andExpect(jsonPath("$.playedCount").value(nullValue()));
        playedGames(played).andExpect(jsonPath("$[0]", hasKey("playedCount")))
                .andExpect(jsonPath("$[0].playedCount").value(nullValue()));
        history(played, "").andExpect(jsonPath("$.content[0]", hasKey("playedCount")))
                .andExpect(jsonPath("$.content[0].playedCount").value(nullValue()));

        confirm(game, played, walkIn).andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredCount").value(3))
                .andExpect(jsonPath("$.playedCount").value(2));

        detail(game, played).andExpect(jsonPath("$.playedCount").value(2));
        playedGames(played).andExpect(jsonPath("$[0].playedCount").value(2));
        // The item counts players in that game; the top level still counts the caller's games
        history(noShow, "").andExpect(jsonPath("$.content[0].playedCount").value(2))
                .andExpect(jsonPath("$.playedCount").value(0));
    }

    @Test
    void playedCountIsZeroWhenNobodyPlayed() throws Exception {
        GameEntity game = upcomingGame(5, "10.00");
        UserEntity noShow = player("No Show", "10.00");
        register(game, noShow);
        kickOff(game);

        confirm(game).andExpect(status().isOk()).andExpect(jsonPath("$.playedCount").value(0));

        detail(game, noShow).andExpect(jsonPath("$.playedCount").value(0));
        playedGames(noShow).andExpect(jsonPath("$[0].playedCount").value(0));
        history(noShow, "").andExpect(jsonPath("$.content[0].playedCount").value(0));
    }

    @Test
    void queryCountDoesNotGrowWithGames() throws Exception {
        UserEntity ana = player("Ana", "100.00");
        confirmedGame(ana, 1, true);
        long list = countStatements(() -> playedGames(ana));
        long history = countStatements(() -> history(ana, ""));

        for (int daysAgo = 2; daysAgo <= 5; daysAgo++) {
            confirmedGame(ana, daysAgo, true);
        }

        assertThat(list).isPositive();
        assertThat(countStatements(() -> playedGames(ana))).isEqualTo(list);
        assertThat(countStatements(() -> history(ana, ""))).isEqualTo(history);
    }

    // ---- the caller's own history ----

    @Test
    void historyHoldsEveryOutcomeWithAllTimeTotals() throws Exception {
        UserEntity ana = player("Ana", "100.00");
        GameEntity upcoming = upcomingGame(5, "10.00");
        register(upcoming, ana);
        GameEntity unconfirmed = upcomingGame(5, "10.00");
        register(unconfirmed, ana);
        startedDaysAgo(unconfirmed, 1);
        GameEntity played = confirmedGame(ana, 2, true);
        GameEntity noShow = confirmedGame(ana, 3, false);
        GameEntity withdrew = upcomingGame(5, "10.00");
        register(withdrew, ana);
        withdraw(withdrew, ana);
        startedDaysAgo(withdrew, 4);
        GameEntity cancelled = upcomingGame(5, "10.00");
        register(cancelled, ana);
        perform(post("/api/captain/games/{id}/cancel", cancelled.getId()).with(asCaptain()));
        startedDaysAgo(cancelled, 5);

        expectTotals(history(ana, ""), 5, 1)
                .andExpect(jsonPath("$.content[*].gameId", contains(
                        id(unconfirmed), id(played), id(noShow), id(withdrew), id(cancelled))))
                .andExpect(jsonPath("$.content[*].outcome", contains(
                        "PLAYED", "PLAYED", "NO_SHOW", "WITHDREW", "CANCELLED")))
                .andExpect(jsonPath("$.content[*].feeStatus", contains(
                        "PENDING", "FINAL", "FINAL", "NONE", "NONE")))
                .andExpect(jsonPath("$.content[2].charged").value(5.0));
        expectTotals(history(ana, "?page=1&size=2"), 5, 3)
                .andExpect(jsonPath("$.content[*].gameId", contains(id(noShow), id(withdrew))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?size=0", "?size=51", "?page=-1"})
    void badPagesAreRefused(String query) throws Exception {
        history(captain, query).andExpect(status().isBadRequest());
    }

    // ---- Helpers ----

    // A $10 game the user registered for, already confirmed
    private GameEntity confirmedGame(UserEntity user, int daysAgo, boolean played) throws Exception {
        GameEntity game = upcomingGame(5, "10.00");
        register(game, user).andExpect(status().isOk());
        startedDaysAgo(game, daysAgo);
        (played ? confirm(game, user) : confirm(game)).andExpect(status().isOk());
        return game;
    }

    private void startedDaysAgo(GameEntity game, int days) {
        entityManager.flush();
        entityManager.createQuery("update GameEntity g set g.startsAt = :startsAt where g.id = :id")
                .setParameter("startsAt", daysAgo(days)).setParameter("id", game.getId()).executeUpdate();
        entityManager.clear();
    }

    private static Instant daysAgo(int days) {
        return Instant.now().minus(Duration.ofDays(days));
    }

    private static int id(GameEntity game) {
        return game.getId().intValue();
    }

    private ResultActions detail(GameEntity game, UserEntity user) throws Exception {
        return perform(get("/api/games/{id}", game.getId()).with(asPlayer(user)));
    }

    private ResultActions playedGames(UserEntity user) throws Exception {
        return perform(get("/api/games?status=PLAYED").with(asPlayer(user))).andExpect(status().isOk());
    }

    private ResultActions history(UserEntity user, String query) throws Exception {
        return perform(get(HISTORY + query).with(asPlayer(user)));
    }

    // Ana's all-time totals are the same on every page: two played ($20) and half a no-show ($5)
    private static ResultActions expectTotals(ResultActions result, int totalElements, int totalPages)
            throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(totalElements))
                .andExpect(jsonPath("$.totalPages").value(totalPages))
                .andExpect(jsonPath("$.playedCount").value(2))
                .andExpect(jsonPath("$.totalCharged").value(25.0));
    }
}
