package com.mikey.gongsoccer.config;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.support.CaptainApiTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Goes through the real filter chain (MockMvc picks up registered filters), Spring Security included
@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingTest extends CaptainApiTest {
    @Test
    void logsSuccessfulRequest(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/captain/team/players").with(asCaptain()))
                .andExpect(status().isOk());

        assertThat(requestLines(output)).singleElement().satisfies(line ->
                assertThat(line).matches(linePattern("GET", "/api/captain/team/players", 200)));
    }

    @Test
    void logsRequestWithoutTokenRefusedBySecurity(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/captain/team/players"))
                .andExpect(status().isUnauthorized());

        assertThat(requestLines(output)).singleElement().satisfies(line ->
                assertThat(line).matches(linePattern("GET", "/api/captain/team/players", 401)));
    }

    @Test
    void logsRequestForbiddenBySecurity(CapturedOutput output) throws Exception {
        UserEntity player = createMember("ROLE_PLAYER", "Sam Patel");

        mockMvc.perform(get("/api/captain/team/players").with(asPlayer(player)))
                .andExpect(status().isForbidden());

        assertThat(requestLines(output)).singleElement().satisfies(line ->
                assertThat(line).matches(linePattern("GET", "/api/captain/team/players", 403)));
    }

    @Test
    void logsNotFound(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/no-such-route").with(asCaptain()))
                .andExpect(status().isNotFound());

        assertThat(requestLines(output)).singleElement().satisfies(line ->
                assertThat(line).matches(linePattern("GET", "/api/no-such-route", 404)));
    }

    @Test
    void neverLogsTheQueryString(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/captain/team/players?token=secret-value&page=2").with(asCaptain()))
                .andExpect(status().isOk());

        assertThat(requestLines(output)).singleElement().satisfies(line -> {
            assertThat(line).matches(linePattern("GET", "/api/captain/team/players", 200));
            assertThat(line).doesNotContain("?", "token", "secret-value", "page=");
        });
    }

    @Test
    void skipsCorsPreflight(CapturedOutput output) throws Exception {
        mockMvc.perform(options("/api/captain/team/players")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET"));

        assertThat(requestLines(output)).isEmpty();
    }

    private static List<String> requestLines(CapturedOutput output) {
        return output.getOut().lines()
                .filter(line -> line.contains(RequestLoggingFilter.LOGGER_NAME))
                .toList();
    }

    // e.g. "... INFO ... gongsoccer.requests : GET    /api/games    200    34 ms"
    private static String linePattern(String method, String path, int status) {
        return ".*\\bINFO\\b.*" + Pattern.quote(RequestLoggingFilter.LOGGER_NAME) + ".*\\s"
                + method + "\\s+" + Pattern.quote(path) + "\\s+" + status + "\\s+\\d+ ms\\s*$";
    }
}
