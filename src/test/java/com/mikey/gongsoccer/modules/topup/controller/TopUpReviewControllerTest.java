package com.mikey.gongsoccer.modules.topup.controller;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.support.CaptainApiTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TopUpReviewControllerTest extends CaptainApiTest {
    @Test
    void listIncludesFullNameOrNullOldestFirst() throws Exception {
        UserEntity named = createMember("ROLE_PLAYER", "Sam Patel");
        UserEntity unnamed = createMember("ROLE_PLAYER", null);
        Long second = createTopUp(unnamed, 2);
        Long first = createTopUp(named, 1);

        mockMvc.perform(get("/api/captain/top-ups?status=PENDING&page=0&size=2").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(first))
                .andExpect(jsonPath("$.content[0].userId").value(named.getId()))
                .andExpect(jsonPath("$.content[0].userEmail").value(named.getEmail()))
                .andExpect(jsonPath("$.content[0].userFullName").value("Sam Patel"))
                .andExpect(jsonPath("$.content[0].amount").value(50.0))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].createdAt").value("1970-01-01T00:00:01Z"))
                .andExpect(jsonPath("$.content[0].reviewedAt").value(nullValue()))
                .andExpect(jsonPath("$.content[1].id").value(second))
                .andExpect(jsonPath("$.content[1].userEmail").value(unnamed.getEmail()))
                .andExpect(jsonPath("$.content[1]").value(hasKey("userFullName")))
                .andExpect(jsonPath("$.content[1].userFullName").value(nullValue()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2));
    }

    @Test
    void listUsesOnePageQueryAndOneCountQuery() throws Exception {
        for (int i = 1; i <= 5; i++) {
            createTopUp(createMember("ROLE_PLAYER", "Player " + i), i);
        }

        long statements = countStatements(() ->
                mockMvc.perform(get("/api/captain/top-ups?size=5").with(asCaptain()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.content.length()").value(5)));

        // The captain's team id, the page query, and the count query (skipped when the page is not full)
        assertThat(statements).isBetween(2L, 3L);
    }

    @ParameterizedTest
    @CsvSource({"approve,APPROVED", "reject,REJECTED"})
    void reviewReturnsFullName(String action, String expectedStatus) throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", "Sam Patel");
        Long id = createTopUp(player, 1);

        mockMvc.perform(post("/api/captain/top-ups/{id}/{action}", id, action).with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.userEmail").value(player.getEmail()))
                .andExpect(jsonPath("$.userFullName").value("Sam Patel"))
                .andExpect(jsonPath("$.status").value(expectedStatus));
    }

    @ParameterizedTest
    @CsvSource({"approve,APPROVED", "reject,REJECTED"})
    void reviewWorksWithoutProfile(String action, String expectedStatus) throws Exception {
        Long id = createTopUp(createMember("ROLE_PLAYER", null), 1);

        mockMvc.perform(post("/api/captain/top-ups/{id}/{action}", id, action).with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(hasKey("userFullName")))
                .andExpect(jsonPath("$.userFullName").value(nullValue()))
                .andExpect(jsonPath("$.status").value(expectedStatus));
    }

    @Test
    void listShowsOnlyOwnTeamRequests() throws Exception {
        UserEntity ownPlayer = createMember("ROLE_PLAYER", "Own Player");
        TeamEntity otherTeam = createTeam("Other team");
        UserEntity otherCaptain = createMember(otherTeam, "ROLE_CAPTAIN", "Other Captain");
        UserEntity otherPlayer = createMember(otherTeam, "ROLE_PLAYER", "Other Player");
        Long own = createTopUp(ownPlayer, 2);
        Long other = createTopUp(otherPlayer, 1);

        mockMvc.perform(get("/api/captain/top-ups").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(own))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/captain/top-ups").with(asCaptain(otherCaptain)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(other))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @ParameterizedTest
    @CsvSource({"approve", "reject"})
    void reviewOfAnotherTeamsRequestIsNotFoundAndChangesNothing(String action) throws Exception {
        TeamEntity otherTeam = createTeam("Other team");
        createMember(otherTeam, "ROLE_CAPTAIN", "Other Captain");
        UserEntity otherPlayer = createMember(otherTeam, "ROLE_PLAYER", "Other Player");
        Long id = createTopUp(otherPlayer, 1);

        mockMvc.perform(post("/api/captain/top-ups/{id}/{action}", id, action).with(asCaptain()))
                .andExpect(status().isNotFound());

        entityManager.clear();
        assertThat(entityManager.find(TopUpRequestEntity.class, id).getStatus()).isEqualTo(TopUpStatus.PENDING);
        assertThat(entityManager.find(UserEntity.class, otherPlayer.getId()).getBalance()).isEqualByComparingTo("0");
        assertThat(entityManager.find(TeamEntity.class, team.getId()).getFundBalance()).isEqualByComparingTo("0");
        assertThat(entityManager.find(TeamEntity.class, otherTeam.getId()).getFundBalance()).isEqualByComparingTo("0");
    }

    @ParameterizedTest
    @CsvSource({"approve", "reject"})
    void reviewOfAnotherTeamsReviewedRequestIsNotFoundNotConflict(String action) throws Exception {
        TeamEntity otherTeam = createTeam("Other team");
        UserEntity otherPlayer = createMember(otherTeam, "ROLE_PLAYER", "Other Player");
        Long id = createTopUp(otherPlayer, 1);
        entityManager.createNativeQuery("update top_up_requests set status = 'REJECTED' where id = :id")
                .setParameter("id", id)
                .executeUpdate();

        mockMvc.perform(post("/api/captain/top-ups/{id}/{action}", id, action).with(asCaptain()))
                .andExpect(status().isNotFound());
    }

    @Test
    void approveCreditsOwnTeamFundOnly() throws Exception {
        UserEntity ownPlayer = createMember("ROLE_PLAYER", "Own Player");
        TeamEntity otherTeam = createTeam("Other team");
        Long id = createTopUp(ownPlayer, 1);

        mockMvc.perform(post("/api/captain/top-ups/{id}/approve", id).with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        entityManager.clear();
        assertThat(entityManager.find(UserEntity.class, ownPlayer.getId()).getBalance()).isEqualByComparingTo("50");
        assertThat(entityManager.find(TeamEntity.class, team.getId()).getFundBalance()).isEqualByComparingTo("50");
        assertThat(entityManager.find(TeamEntity.class, otherTeam.getId()).getFundBalance()).isEqualByComparingTo("0");
    }

    // Dated in 1970 so these come before any requests already in the database
    private Long createTopUp(UserEntity user, long epochSecond) {
        TopUpRequestEntity request = new TopUpRequestEntity();
        request.setUserEntity(user);
        request.setAmount(new BigDecimal("50.00"));
        request.setStatus(TopUpStatus.PENDING);
        entityManager.persist(request);
        entityManager.flush();
        entityManager.createNativeQuery("update top_up_requests set created_at = :createdAt where id = :id")
                .setParameter("createdAt", Instant.ofEpochSecond(epochSecond))
                .setParameter("id", request.getId())
                .executeUpdate();
        entityManager.clear();
        return request.getId();
    }
}
