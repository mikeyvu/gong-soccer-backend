package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// One card on the Game history screen.
// outcome: PLAYED (also while not confirmed), NO_SHOW or NOT_JOINED. charged is what the caller has paid and not had back.
// feeStatus: NONE, PENDING (the captain has not confirmed the game yet) or FINAL.
// confirmedAt and playedCount are null until the captain confirms.
public record PastGameResponse(
        Long gameId,
        OffsetDateTime startsAt,
        String location,
        BigDecimal fee,
        String outcome,
        BigDecimal charged,
        String feeStatus,
        OffsetDateTime confirmedAt,
        long registeredCount,
        Long playedCount) {
}
