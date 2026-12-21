package com.mikey.gongsoccer.modules.team.controller;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.support.CaptainApiTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TeamControllerTest extends CaptainApiTest {
    @Test
    void playersIncludeTheirRole() throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", "Sam Patel");
        entityManager.flush();
        entityManager.clear();

        // Sorted by name: Casey, then Sam
        mockMvc.perform(get("/api/captain/team/players").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value(captain.getId()))
                .andExpect(jsonPath("$[0].role").value("CAPTAIN"))
                .andExpect(jsonPath("$[1].userId").value(player.getId()))
                .andExpect(jsonPath("$[1].email").value(player.getEmail()))
                .andExpect(jsonPath("$[1].fullName").value("Sam Patel"))
                .andExpect(jsonPath("$[1].balance").value(0.0))
                .andExpect(jsonPath("$[1].role").value("PLAYER"));
    }

    @Test
    void playerWithoutProfileStillHasRole() throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", null);
        entityManager.flush();
        entityManager.clear();

        String playerRow = "$[?(@.userId == " + player.getId() + ")]";
        mockMvc.perform(get("/api/captain/team/players").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(playerRow + ".fullName").value(contains(nullValue())))
                .andExpect(jsonPath(playerRow + ".role").value("PLAYER"));
    }

    @Test
    void queryCountDoesNotGrowWithPlayers() throws Exception {
        createMember("ROLE_PLAYER", "Player 0");
        long withOnePlayer = countStatements(this::requestPlayers);

        for (int i = 1; i <= 4; i++) {
            createMember("ROLE_PLAYER", "Player " + i);
        }
        long withFivePlayers = countStatements(this::requestPlayers);

        assertThat(withOnePlayer).isPositive();
        assertThat(withFivePlayers).isEqualTo(withOnePlayer);
    }

    private void requestPlayers() throws Exception {
        mockMvc.perform(get("/api/captain/team/players").with(asCaptain())).andExpect(status().isOk());
    }
}
