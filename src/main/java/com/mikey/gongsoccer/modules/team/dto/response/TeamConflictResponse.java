package com.mikey.gongsoccer.modules.team.dto.response;

// 409 body so the frontend can tell "already on this team" from "already on another team"
public record TeamConflictResponse(String reason) {
    public static final String ALREADY_MEMBER = "ALREADY_MEMBER";
    public static final String ALREADY_IN_A_TEAM = "ALREADY_IN_A_TEAM";
}
