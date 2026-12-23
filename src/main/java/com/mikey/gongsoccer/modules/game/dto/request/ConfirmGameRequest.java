package com.mikey.gongsoccer.modules.game.dto.request;

import java.util.List;

// Everyone who took part, whether they registered, were on the wait list or just turned up
public record ConfirmGameRequest(List<Long> playedUserIds) {
}
