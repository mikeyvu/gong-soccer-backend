package com.mikey.gongsoccer.modules.topup.dto.response;

import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CaptainTopUpResponse(
        Long id,
        Long userId,
        String userEmail,
        BigDecimal amount,
        TopUpStatus status,
        Instant createdAt,
        Instant reviewedAt) {
    public static CaptainTopUpResponse from(TopUpRequestEntity entity) {
        return new CaptainTopUpResponse(
                entity.getId(),
                entity.getUserEntity().getId(),
                entity.getUserEntity().getEmail(),
                entity.getAmount(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getReviewedAt());
    }
}
