package com.mikey.gongsoccer.modules.game.dto.request;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

// startsAt must carry an offset, e.g. "2026-12-26T16:00:00+11:00"
public record GameRequest(OffsetDateTime startsAt, String location, Integer maxPlayers, BigDecimal fee) {
}
