package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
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

// The Game history screen: how many played, the outcome filter, and the captain's "Didn't join" games
class GameHistoryTest extends GameApiTest {
    private static final String NOT_JOINED = "/api/captain/games/not-joined";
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
        notJoined("").andExpect(jsonPath("$.content[0].playedCount").value(0));
    }

    @Test
    void queryCountDoesNotGrowWithGames() throws Exception {
        UserEntity ana = player("Ana", "100.00");
        confirmedGame(ana, 1, true);
        long list = countStatements(() -> playedGames(ana));
        long history = countStatements(() -> history(ana, ""));
        long filtered = countStatements(() -> history(ana, "?outcome=PLAYED"));
        long notJoined = countStatements(() -> notJoined(""));

        for (int daysAgo = 2; daysAgo <= 5; daysAgo++) {
            confirmedGame(ana, daysAgo, true);
        }

        assertThat(list).isPositive();
        assertThat(countStatements(() -> playedGames(ana))).isEqualTo(list);
        assertThat(countStatements(() -> history(ana, ""))).isEqualTo(history);
        assertThat(countStatements(() -> history(ana, "?outcome=PLAYED"))).isEqualTo(filtered);
        assertThat(countStatements(() -> notJoined(""))).isEqualTo(notJoined);
    }

    // ---- outcome filter ----

    @Test
    void outcomeFiltersGamesAndPagesButNotTheAllTimeTotals() throws Exception {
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

        expectTotals(history(ana, "?outcome=PLAYED"), 2, 1)
                .andExpect(jsonPath("$.content[*].gameId", contains(id(unconfirmed), id(played))))
                .andExpect(jsonPath("$.content[*].outcome", contains("PLAYED", "PLAYED")))
                .andExpect(jsonPath("$.content[*].feeStatus", contains("PENDING", "FINAL")));
        expectTotals(history(ana, "?outcome=PLAYED&page=1&size=1"), 2, 2)
                .andExpect(jsonPath("$.content[*].gameId", contains(id(played))));
        expectTotals(history(ana, "?outcome=NO_SHOW"), 1, 1)
                .andExpect(jsonPath("$.content[*].gameId", contains(id(noShow))))
                .andExpect(jsonPath("$.content[0].outcome").value("NO_SHOW"))
                .andExpect(jsonPath("$.content[0].charged").value(5.0));
        expectTotals(history(ana, ""), 5, 1)
                .andExpect(jsonPath("$.content[*].gameId", contains(
                        id(unconfirmed), id(played), id(noShow), id(withdrew), id(cancelled))))
                .andExpect(jsonPath("$.content[*].outcome", contains(
                        "PLAYED", "PLAYED", "NO_SHOW", "WITHDREW", "CANCELLED")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"WITHDREW", "CANCELLED", "played", "nonsense"})
    void otherOutcomesAreRefused(String outcome) throws Exception {
        history(captain, "?outcome=" + outcome).andExpect(status().isBadRequest());
    }

    // ---- not joined ----

    @Test
    void notJoinedHoldsOnlyPastTeamGamesTheCaptainWasNotIn() throws Exception {
        captain = entityManager.merge(captain);
        captain.setBalance(new BigDecimal("100.00"));
        UserEntity ana = player("Ana", "100.00");

        GameEntity neverSignedUp = game(team, 5, "10.00", daysAgo(1));
        GameEntity withdrew = upcomingGame(5, "10.00");
        register(withdrew, captain);
        withdraw(withdrew, captain);
        startedDaysAgo(withdrew, 2);
        GameEntity stillWaiting = upcomingGame(1, "10.00");
        register(stillWaiting, ana);
        register(stillWaiting, captain);
        startedDaysAgo(stillWaiting, 3);
        GameEntity waitedThenConfirmed = upcomingGame(1, "10.00");
        register(waitedThenConfirmed, ana);
        register(waitedThenConfirmed, captain);
        startedDaysAgo(waitedThenConfirmed, 4);
        confirm(waitedThenConfirmed, ana).andExpect(status().isOk());

        // Left out: played (confirmed or not), no-show, cancelled, upcoming and another team's game
        confirmedGame(captain, 5, true);
        confirmedGame(captain, 6, false);
        GameEntity unconfirmed = upcomingGame(5, "10.00");
        register(unconfirmed, captain);
        startedDaysAgo(unconfirmed, 7);
        GameEntity cancelled = upcomingGame(5, "10.00");
        perform(post("/api/captain/games/{id}/cancel", cancelled.getId()).with(asCaptain()));
        startedDaysAgo(cancelled, 8);
        upcomingGame(5, "10.00");
        TeamEntity otherTeam = createTeam("Other team");
        GameEntity otherTeamsGame = game(otherTeam, 5, "10.00", daysAgo(1));

        notJoined("").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(
                        id(neverSignedUp), id(withdrew), id(stillWaiting), id(waitedThenConfirmed))))
                .andExpect(jsonPath("$.content[*].myStatus", contains("NONE", "WITHDRAWN", "WAITLISTED", "NONE")))
                .andExpect(jsonPath("$.content[*].status", contains("PLAYED", "PLAYED", "PLAYED", "PLAYED")))
                .andExpect(jsonPath("$.content[3].playedCount").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(1));
        notJoined("?page=1&size=3").andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(id(waitedThenConfirmed))))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));

        UserEntity otherCaptain = createMember(otherTeam, "ROLE_CAPTAIN", "Other Captain");
        perform(get(NOT_JOINED).with(asCaptain(otherCaptain))).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(id(otherTeamsGame))));
    }

    @Test
    void notJoinedIsForCaptainsOnly() throws Exception {
        perform(get(NOT_JOINED).with(asPlayer(player("Ana", "0.00")))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"?size=0", "?size=51", "?page=-1"})
    void badPagesAreRefused(String query) throws Exception {
        notJoined(query).andExpect(status().isBadRequest());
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

    private ResultActions notJoined(String query) throws Exception {
        return perform(get(NOT_JOINED + query).with(asCaptain()));
    }

    // Ana's all-time totals are the same whatever the filter: two played ($20) and half a no-show ($5)
    private static ResultActions expectTotals(ResultActions result, int totalElements, int totalPages)
            throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(totalElements))
                .andExpect(jsonPath("$.totalPages").value(totalPages))
                .andExpect(jsonPath("$.playedCount").value(2))
                .andExpect(jsonPath("$.totalCharged").value(25.0));
    }
}
