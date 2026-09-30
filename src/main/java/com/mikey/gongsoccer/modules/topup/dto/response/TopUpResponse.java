package com.mikey.gongsoccer.modules.topup.dto.response;

import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record TopUpResponse(Long id, BigDecimal amount, TopUpStatus status, Instant createdAt) {
    public static TopUpResponse from(TopUpRequestEntity entity) {
        return new TopUpResponse(entity.getId(), entity.getAmount(), entity.getStatus(), entity.getCreatedAt());
    }
}
