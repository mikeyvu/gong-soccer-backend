package com.mikey.gongsoccer.modules.team.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

// Same shape as a login memberships[] entry, so the frontend can add it to its list.
// joinCode is only set in the create response (the caller is the captain); players never get it.
public record TeamSetupResponse(Team team, String role) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Team(Long id, String name, String location, String joinCode) {
    }
}
