package com.mikey.gongsoccer.common.exception;

import lombok.Getter;

import java.util.List;

// A 409 the frontend can tell apart: ApiExceptionHandler returns { "reason": ... }
@Getter
public class ConflictException extends RuntimeException {
    private final String reason;
    // The users the reason applies to, when it isn't about the caller; otherwise null and left out of the response
    private final List<Long> userIds;

    public ConflictException(String reason) {
        this(reason, null);
    }

    public ConflictException(String reason, List<Long> userIds) {
        super(reason);
        this.reason = reason;
        this.userIds = userIds;
    }
}
