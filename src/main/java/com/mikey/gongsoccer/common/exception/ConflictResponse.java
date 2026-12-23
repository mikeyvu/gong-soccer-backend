package com.mikey.gongsoccer.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

public record ConflictResponse(
        String reason,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<Long> userIds) {
}
