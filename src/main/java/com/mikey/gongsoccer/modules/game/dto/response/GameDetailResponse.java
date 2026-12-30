package com.mikey.gongsoccer.modules.game.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

// The list fields plus the player list, wait list and (captains only) feesCollected
public record GameDetailResponse(
        Long id,
        OffsetDateTime startsAt,
        String location,
        int maxPlayers,
        BigDecimal fee,
        String status,
        long registeredCount,
        long waitlistCount,
        String myStatus,
        Integer myWaitlistPosition,
        String myFeeStatus,
        OffsetDateTime confirmedAt,
        Long playedCount,
        List<Player> players,
        List<WaitlistEntry> waitlist,
        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal feesCollected) {

    // email is only sent to captains. attendance is null until the captain confirms, then PLAYED or NO_SHOW.
    public record Player(
            Long userId,
            String fullName,
            @JsonInclude(JsonInclude.Include.NON_NULL) String email,
            String avatarUrl,
            OffsetDateTime registeredAt,
            String attendance) {
    }

    public record WaitlistEntry(
            Long userId,
            String fullName,
            @JsonInclude(JsonInclude.Include.NON_NULL) String email,
            String avatarUrl,
            int position,
            OffsetDateTime joinedAt) {
    }
}
