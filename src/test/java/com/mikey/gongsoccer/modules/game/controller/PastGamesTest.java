package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.entity.Attendance;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GET /api/games/history: the one list behind the Game history screen
class PastGamesTest extends GameApiTest {
    private static final ZoneId SYDNEY = ZoneId.of("Australia/Sydney");

    // ---- Outcomes and who sees what ----

    @Test
    void captainSeesOwnGamesMixedWithTheOnesTheyDidNotJoin() throws Exception {
        Fixture f = new Fixture(captain);

        expectGames(captainList("&size=6"), f.unconfirmed, f.neverSignedUp, f.played, f.withdrew, f.noShow, f.waited)
                .andExpect(jsonPath("$.content[*].outcome", contains(
                        "PLAYED", "NOT_JOINED", "PLAYED", "NOT_JOINED", "NO_SHOW", "NOT_JOINED")))
                .andExpect(jsonPath("$.size").value(6));
        expectGames(captainList("&outcome=PLAYED"), f.unconfirmed, f.played);
        expectGames(captainList("&outcome=NO_SHOW"), f.noShow);
        expectGames(captainList("&outcome=NOT_JOINED"), f.neverSignedUp, f.withdrew, f.waited);
    }

    @Test
    void playerSeesOnlyGamesTheyHadASpotIn() throws Exception {
        UserEntity ana = player("Ana", "0.00");
        Fixture f = new Fixture(ana);

        expectGames(playerList(ana, ""), f.unconfirmed, f.played, f.noShow)
                .andExpect(jsonPath("$.content[*].outcome", contains("PLAYED", "PLAYED", "NO_SHOW")));
        expectGames(playerList(ana, "&outcome=PLAYED"), f.unconfirmed, f.played);
        expectGames(playerList(ana, "&outcome=NO_SHOW"), f.noShow);
    }

    @Test
    void itemsHoldTheContractFields() throws Exception {
        UserEntity ana = player("Ana", "0.00");
        UserEntity ben = player("Ben", "0.00");
        GameEntity unconfirmed = pastGame("2025-07-04T18:00");
        registration(unconfirmed, captain, RegistrationStatus.REGISTERED, null, "10.00");
        registration(unconfirmed, ana, RegistrationStatus.WAITLISTED, null, "10.00");
        GameEntity noShow = pastGame("2025-07-03T18:00");
        registration(noShow, captain, RegistrationStatus.REGISTERED, Attendance.NO_SHOW, "5.00");
        registration(noShow, ana, RegistrationStatus.REGISTERED, Attendance.PLAYED, "10.00");
        registration(noShow, ben, RegistrationStatus.REGISTERED, Attendance.PLAYED, "10.00");
        noShow.setConfirmedAt(at("2025-07-03T20:00"));
        // Still waiting when it started: the held fee isn't shown for a game the captain didn't join
        GameEntity waited = pastGame("2025-07-02T18:00");
        registration(waited, captain, RegistrationStatus.WAITLISTED, null, "10.00");

        expectGames(captainList(""), unconfirmed, noShow, waited)
                .andExpect(jsonPath("$.content[0].startsAt").value("2025-07-04T18:00:00+10:00"))
                .andExpect(jsonPath("$.content[0].location").value("Beaton Park"))
                .andExpect(jsonPath("$.content[0].fee").value(10.0))
                .andExpect(jsonPath("$.content[0].outcome").value("PLAYED"))
                .andExpect(jsonPath("$.content[0].charged").value(10.0))
                .andExpect(jsonPath("$.content[0].feeStatus").value("PENDING"))
                .andExpect(jsonPath("$.content[0]", hasKey("confirmedAt")))
                .andExpect(jsonPath("$.content[0].confirmedAt").value(nullValue()))
                .andExpect(jsonPath("$.content[0].registeredCount").value(1))
                .andExpect(jsonPath("$.content[0]", hasKey("playedCount")))
                .andExpect(jsonPath("$.content[0].playedCount").value(nullValue()))
                .andExpect(jsonPath("$.content[1].outcome").value("NO_SHOW"))
                .andExpect(jsonPath("$.content[1].charged").value(5.0))
                .andExpect(jsonPath("$.content[1].feeStatus").value("FINAL"))
                .andExpect(jsonPath("$.content[1].confirmedAt").value("2025-07-03T20:00:00+10:00"))
                .andExpect(jsonPath("$.content[1].registeredCount").value(3))
                .andExpect(jsonPath("$.content[1].playedCount").value(2))
                .andExpect(jsonPath("$.content[2].outcome").value("NOT_JOINED"))
                .andExpect(jsonPath("$.content[2].charged").value(0))
                .andExpect(jsonPath("$.content[2].feeStatus").value("NONE"))
                .andExpect(jsonPath("$.content[2].registeredCount").value(0));
    }

    @Test
    void anotherTeamsGamesNeverShow() throws Exception {
        TeamEntity otherTeam = createTeam("Other team");
        UserEntity otherCaptain = createMember(otherTeam, "ROLE_CAPTAIN", "Other Captain");
        GameEntity ours = pastGame("2025-07-01T18:00");
        GameEntity theirs = game(otherTeam, 5, "10.00", at("2025-07-02T18:00"));

        expectGames(captainList(""), ours);
        expectGames(captainList("&outcome=NOT_JOINED"), ours);
        expectGames(perform(get("/api/games/history").with(asCaptain(otherCaptain))), theirs);

        // Not even with a spot in one
        registration(theirs, captain, RegistrationStatus.REGISTERED, null, "10.00");
        expectGames(captainList(""), ours);
    }

    // ---- Sort ----

    @Test
    void sortsByStartThenIdInTheSameDirection() throws Exception {
        GameEntity late = pastGame("2025-07-02T18:00");
        GameEntity tiedFirst = pastGame("2025-07-01T18:00");
        GameEntity tiedSecond = pastGame("2025-07-01T18:00");
        GameEntity early = pastGame("2025-06-30T18:00");

        expectGames(captainList(""), late, tiedSecond, tiedFirst, early);
        expectGames(captainList("&sort=NEWEST"), late, tiedSecond, tiedFirst, early);
        expectGames(captainList("&sort=OLDEST"), early, tiedFirst, tiedSecond, late);
        // The tie holds across a page break
        expectPage(captainList("&sort=OLDEST&page=1&size=2"), 4, 2, tiedSecond, late);
    }

    // ---- Dates ----

    @Test
    void datesIncludeTheWholeFirstAndLastDay() throws Exception {
        GameEntity before = pastGame("2025-06-30T23:59");
        GameEntity firstMinute = pastGame("2025-07-01T00:00");
        GameEntity lastMinute = pastGame("2025-07-02T23:59");
        GameEntity after = pastGame("2025-07-03T00:00");

        expectGames(captainList("&from=2025-07-01&to=2025-07-02"), lastMinute, firstMinute);
        expectGames(captainList("&from=2025-07-01"), after, lastMinute, firstMinute);
        expectGames(captainList("&to=2025-07-02"), lastMinute, firstMinute, before);
        expectGames(captainList("&from=2025-07-03&to=2025-07-03"), after);
        expectGames(captainList("&from=2025-07-04"));
        expectGames(captainList("&from=0001-01-01&to=9999-12-31"), after, lastMinute, firstMinute, before);
    }

    @Test
    void daysWithAClockChangeKeepTheirOwnLength() throws Exception {
        // 6 April 2025 has 25 hours, 5 October 2025 has 23
        GameEntity endOfLongDay = pastGame("2025-04-06T23:59");
        GameEntity afterLongDay = pastGame("2025-04-07T00:00");
        GameEntity endOfShortDay = pastGame("2025-10-05T23:59");
        GameEntity afterShortDay = pastGame("2025-10-06T00:00");

        expectGames(captainList("&from=2025-04-06&to=2025-04-06"), endOfLongDay);
        expectGames(captainList("&from=2025-04-07&to=2025-04-07"), afterLongDay);
        expectGames(captainList("&from=2025-10-05&to=2025-10-05"), endOfShortDay);
        expectGames(captainList("&from=2025-10-06&to=2025-10-06"), afterShortDay);
    }

    // ---- Pages ----

    @Test
    void pagesCountOnlyTheGamesThatMatchEveryFilter() throws Exception {
        GameEntity[] july = new GameEntity[7];
        for (int i = 0; i < july.length; i++) {
            july[i] = pastGame("2025-07-0" + (i + 1) + "T18:00");
        }
        GameEntity joined = pastGame("2025-07-03T12:00");
        registration(joined, captain, RegistrationStatus.REGISTERED, null, "10.00");
        pastGame("2025-06-01T18:00");
        pastGame("2025-08-01T18:00");

        String filters = "&outcome=NOT_JOINED&sort=OLDEST&from=2025-07-01&to=2025-07-31&size=3";
        expectPage(captainList(filters), 7, 3, july[0], july[1], july[2]);
        expectPage(captainList(filters + "&page=1"), 7, 3, july[3], july[4], july[5]);
        expectPage(captainList(filters + "&page=2"), 7, 3, july[6]).andExpect(jsonPath("$.page").value(2));
        expectPage(captainList(filters + "&page=3"), 7, 3);

        // The mixed list pages as one, 5 at a time by default
        expectPage(captainList("&from=2025-07-01&to=2025-07-31"), 8, 2, july[6], july[5], july[4], july[3], july[2])
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(5));
        expectPage(captainList("&from=2025-07-01&to=2025-07-31&page=1"), 8, 2, joined, july[1], july[0]);
    }

    @Test
    void queryCountDoesNotGrowWithThePage() throws Exception {
        mixedGames(1);
        long few = countStatements(() -> captainList("&size=2").andExpect(status().isOk()));
        mixedGames(4);

        assertThat(few).isPositive();
        assertThat(countStatements(() -> captainList("&size=8")
                .andExpect(jsonPath("$.content.length()").value(8)))).isEqualTo(few);
    }

    // ---- Refused ----

    @ParameterizedTest
    @ValueSource(strings = {
            "outcome=WITHDREW", "outcome=played", "sort=newest", "sort=FEE",
            "from=2025-02-30", "from=01/07/2025", "from=nonsense", "to=2025-13-01", "to=2025-07-01T10:00",
            "from=0000-12-31", "to=%2B10000-01-01", "to=%2B999999999-12-31",
            "from=2025-07-02&to=2025-07-01",
            "page=-1", "page=x", "page=2147483647", "size=0", "size=51", "size=x"})
    void invalidValuesAreRefused(String query) throws Exception {
        captainList("&" + query).andExpect(status().isBadRequest());
    }

    @Test
    void playersCannotAskForNotJoined() throws Exception {
        playerList(player("Ana", "0.00"), "&outcome=NOT_JOINED").andExpect(status().isForbidden());
    }

    @Test
    void someoneWithoutATeamIsRefused() throws Exception {
        UserEntity ana = player("Ana", "0.00");
        entityManager.flush();
        entityManager.createQuery("delete from TeamMembershipEntity m where m.userEntity.id = :id")
                .setParameter("id", ana.getId()).executeUpdate();

        playerList(ana, "").andExpect(status().isForbidden());
    }

    @Test
    void replacedEndpointIsGone() throws Exception {
        assertThat(perform(get("/api/captain/games/not-joined").with(asCaptain()))
                .andReturn().getResponse().getStatus()).isBetween(400, 499);
    }

    // ---- Helpers ----

    // Every kind of game for one member, newest first, plus the ones that never show: cancelled and upcoming
    private class Fixture {
        final GameEntity unconfirmed = pastGame("2025-07-06T18:00");
        final GameEntity neverSignedUp = pastGame("2025-07-05T18:00");
        final GameEntity played = pastGame("2025-07-04T18:00");
        final GameEntity withdrew = pastGame("2025-07-03T18:00");
        final GameEntity noShow = pastGame("2025-07-02T18:00");
        final GameEntity waited = pastGame("2025-07-01T18:00");

        Fixture(UserEntity member) {
            registration(unconfirmed, member, RegistrationStatus.REGISTERED, null, "10.00");
            registration(played, member, RegistrationStatus.REGISTERED, Attendance.PLAYED, "10.00");
            played.setConfirmedAt(at("2025-07-04T20:00"));
            registration(withdrew, member, RegistrationStatus.WITHDRAWN, null, "0.00");
            registration(noShow, member, RegistrationStatus.REGISTERED, Attendance.NO_SHOW, "5.00");
            noShow.setConfirmedAt(at("2025-07-02T20:00"));
            registration(waited, member, RegistrationStatus.WAITLISTED, null, "10.00");

            GameEntity cancelled = pastGame("2025-07-03T12:00");
            cancelled.setStatus(GameStatus.CANCELLED);
            registration(cancelled, member, RegistrationStatus.REGISTERED, null, "0.00");
            registration(upcomingGame(5, "10.00"), member, RegistrationStatus.REGISTERED, null, "10.00");
            // Someone else's spot is not the member's
            registration(neverSignedUp, player("Someone Else", "0.00"), RegistrationStatus.REGISTERED, null, "10.00");
        }
    }

    // Per round: one confirmed game the captain played and one they didn't join
    private void mixedGames(int rounds) {
        for (int i = 0; i < rounds; i++) {
            GameEntity played = pastGame("2025-07-01T18:00");
            registration(played, captain, RegistrationStatus.REGISTERED, Attendance.PLAYED, "10.00");
            played.setConfirmedAt(at("2025-07-01T20:00"));
            pastGame("2025-07-01T18:00");
        }
    }

    private GameEntity pastGame(String sydneyTime) {
        return game(team, 5, "10.00", at(sydneyTime));
    }

    private static Instant at(String sydneyTime) {
        return LocalDateTime.parse(sydneyTime).atZone(SYDNEY).toInstant();
    }

    private void registration(GameEntity game, UserEntity user, RegistrationStatus status, Attendance attendance,
                              String feeCharged) {
        GameRegistrationEntity registration = new GameRegistrationEntity();
        registration.setGame(game);
        registration.setUser(user);
        registration.setStatus(status);
        registration.setAttendance(attendance);
        registration.setFeeCharged(new BigDecimal(feeCharged));
        if (status == RegistrationStatus.WAITLISTED) {
            registration.setQueueKey(1L);
        }
        entityManager.persist(registration);
    }

    // query is "" or starts with "&"
    private ResultActions captainList(String query) throws Exception {
        return perform(get(url(query)).with(asCaptain()));
    }

    private ResultActions playerList(UserEntity user, String query) throws Exception {
        return perform(get(url(query)).with(asPlayer(user)));
    }

    // A URI, so MockMvc doesn't encode the query again
    private static URI url(String query) {
        return URI.create("/api/games/history" + query.replaceFirst("&", "?"));
    }

    private static ResultActions expectGames(ResultActions result, GameEntity... games) throws Exception {
        return expectContent(result, games).andExpect(jsonPath("$.totalElements").value(games.length));
    }

    private static ResultActions expectPage(ResultActions result, int totalElements, int totalPages,
                                            GameEntity... games) throws Exception {
        return expectContent(result, games)
                .andExpect(jsonPath("$.totalElements").value(totalElements))
                .andExpect(jsonPath("$.totalPages").value(totalPages));
    }

    private static ResultActions expectContent(ResultActions result, GameEntity... games) throws Exception {
        Object[] ids = Arrays.stream(games).map(game -> game.getId().intValue()).toArray();
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].gameId", ids.length == 0 ? empty() : contains(ids)));
    }
}
