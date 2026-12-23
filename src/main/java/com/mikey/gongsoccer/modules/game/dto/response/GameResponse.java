package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// A game in a list. myStatus, myWaitlistPosition and myFeeStatus (NONE, PENDING or FINAL) describe the caller.
// confirmedAt is null until the captain confirms who played.
public record GameResponse(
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
        OffsetDateTime confirmedAt) {
}
