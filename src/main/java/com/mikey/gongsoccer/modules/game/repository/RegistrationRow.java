package com.mikey.gongsoccer.modules.game.repository;

import com.mikey.gongsoccer.modules.game.entity.Attendance;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;

import java.math.BigDecimal;
import java.time.Instant;

// One registration with the player's name and avatar, loaded in a single query
public record RegistrationRow(
        Long userId,
        String email,
        String fullName,
        String avatarUrl,
        RegistrationStatus status,
        Instant registeredAt,
        Instant joinedAt,
        Long queueKey,
        BigDecimal feeCharged,
        Attendance attendance) {
}
