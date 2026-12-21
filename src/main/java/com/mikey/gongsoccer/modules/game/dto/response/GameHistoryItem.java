package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// outcome: PLAYED, NO_SHOW, WITHDREW or CANCELLED. charged is what the player has paid and not had back.
// feeStatus: NONE, PENDING (the captain has not confirmed the game yet) or FINAL.
public record GameHistoryItem(
        Long gameId,
        OffsetDateTime startsAt,
        String location,
        BigDecimal fee,
        String outcome,
        BigDecimal charged,
        String feeStatus) {
}
