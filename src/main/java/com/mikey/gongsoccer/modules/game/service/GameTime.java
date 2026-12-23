package com.mikey.gongsoccer.modules.game.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

// Game times are shown in the team's time zone, not the viewer's.
// TODO: per-team time zone from the team's location; every team is Australia/Sydney for now.
public final class GameTime {
    public static final ZoneId TEAM_ZONE = ZoneId.of("Australia/Sydney");

    private GameTime() {
    }

    public static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(TEAM_ZONE).toInstant();
    }

    public static OffsetDateTime inTeamZone(Instant instant) {
        return instant == null ? null : instant.atZone(TEAM_ZONE).toOffsetDateTime();
    }
}
