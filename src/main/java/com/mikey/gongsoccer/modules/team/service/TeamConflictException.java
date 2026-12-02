package com.mikey.gongsoccer.modules.team.service;

import com.mikey.gongsoccer.common.exception.ConflictException;

// 409 { "reason": ... } via ApiExceptionHandler
public class TeamConflictException extends ConflictException {
    public TeamConflictException(String reason) {
        super(reason);
    }
}
