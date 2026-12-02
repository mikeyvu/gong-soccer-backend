package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// outcome: PLAYED, WITHDREW or CANCELLED. charged is 0 when the fee was refunded.
public record GameHistoryItem(
        Long gameId,
        OffsetDateTime startsAt,
        String location,
        BigDecimal fee,
        String outcome,
        BigDecimal charged) {
}
