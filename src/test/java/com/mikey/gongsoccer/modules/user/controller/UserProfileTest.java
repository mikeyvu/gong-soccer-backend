package com.mikey.gongsoccer.modules.user.controller;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.entity.UserProfileEntity;
import com.mikey.gongsoccer.support.CaptainApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The caller's name and photo, at login and from GET /api/user/profile
class UserProfileTest extends CaptainApiTest {
    private static final String AVATAR = "/uploads/avatars/1-photo.png";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void loginReturnsNameAndPhoto() throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", "Sam Patel");
        setAvatar(player);

        login(player)
                .andExpect(jsonPath("$.hasProfile").value(true))
                .andExpect(jsonPath("$.user.id").value(player.getId()))
                .andExpect(jsonPath("$.user.email").value(player.getEmail()))
                .andExpect(jsonPath("$.user.roles", contains("ROLE_PLAYER")))
                .andExpect(jsonPath("$.user.fullName").value("Sam Patel"))
                .andExpect(jsonPath("$.user.avatarUrl").value(AVATAR));
    }

    @Test
    void loginWithoutProfileReturnsNulls() throws Exception {
        login(createMember("ROLE_PLAYER", null))
                .andExpect(jsonPath("$.hasProfile").value(false))
                .andExpect(jsonPath("$.user", hasKey("fullName")))
                .andExpect(jsonPath("$.user.fullName").value(nullValue()))
                .andExpect(jsonPath("$.user", hasKey("avatarUrl")))
                .andExpect(jsonPath("$.user.avatarUrl").value(nullValue()));
    }

    @Test
    void profileReturnsNameAndTheSamePhotoAsTheTeamList() throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", "Sam Patel");
        setAvatar(player);
        flushAndClear();

        mockMvc.perform(get("/api/user/profile").with(asPlayer(player)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$.id").value(player.getId()))
                .andExpect(jsonPath("$.email").value(player.getEmail()))
                .andExpect(jsonPath("$.fullName").value("Sam Patel"))
                .andExpect(jsonPath("$.avatarUrl").value(AVATAR));
        mockMvc.perform(get("/api/captain/team/players").with(asCaptain()))
                .andExpect(jsonPath("$[?(@.userId == " + player.getId() + ")].avatarUrl").value(AVATAR));
    }

    @Test
    void profileWithoutPhotoOrWithoutProfileHasNulls() throws Exception {
        UserEntity noProfile = createMember("ROLE_PLAYER", null);
        flushAndClear();

        mockMvc.perform(get("/api/user/profile").with(asCaptain()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Casey Captain"))
                .andExpect(jsonPath("$", hasKey("avatarUrl")))
                .andExpect(jsonPath("$.avatarUrl").value(nullValue()));
        mockMvc.perform(get("/api/user/profile").with(asPlayer(noProfile)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(noProfile.getId()))
                .andExpect(jsonPath("$.email").value(noProfile.getEmail()))
                .andExpect(jsonPath("$", hasKey("fullName")))
                .andExpect(jsonPath("$.fullName").value(nullValue()))
                .andExpect(jsonPath("$", hasKey("avatarUrl")))
                .andExpect(jsonPath("$.avatarUrl").value(nullValue()));
    }

    @Test
    void profileNeedsASignedInUser() throws Exception {
        mockMvc.perform(get("/api/user/profile")).andExpect(status().isUnauthorized());
    }

    private void setAvatar(UserEntity user) {
        entityManager.flush();
        entityManager.find(UserProfileEntity.class, user.getId()).setAvatar(AVATAR);
    }

    // With a random password set for this test only
    private ResultActions login(UserEntity user) throws Exception {
        String password = UUID.randomUUID().toString();
        user.setPasswordHash(passwordEncoder.encode(password));
        flushAndClear();
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(user.getEmail(), password)))
                .andExpect(status().isOk());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
