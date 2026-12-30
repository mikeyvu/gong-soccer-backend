package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// outcome: PLAYED, NO_SHOW, WITHDREW or CANCELLED. charged is what the player has paid and not had back.
// feeStatus: NONE, PENDING (the captain has not confirmed the game yet) or FINAL.
// playedCount: how many played this game, null until the captain confirms.
public record GameHistoryItem(
        Long gameId,
        OffsetDateTime startsAt,
        String location,
        BigDecimal fee,
        String outcome,
        BigDecimal charged,
        String feeStatus,
        Long playedCount) {
}
