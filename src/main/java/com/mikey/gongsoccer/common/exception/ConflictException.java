package com.mikey.gongsoccer.common.exception;

import lombok.Getter;

// A 409 the frontend can tell apart: ApiExceptionHandler returns { "reason": ... }
@Getter
public class ConflictException extends RuntimeException {
    private final String reason;

    public ConflictException(String reason) {
        super(reason);
        this.reason = reason;
    }
}
