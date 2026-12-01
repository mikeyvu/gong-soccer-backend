package com.mikey.gongsoccer.modules.team.service;

import lombok.Getter;

// Turned into 409 { "reason": ... } by TeamSetupController
@Getter
public class TeamConflictException extends RuntimeException {
    private final String reason;

    public TeamConflictException(String reason) {
        super(reason);
        this.reason = reason;
    }
}
