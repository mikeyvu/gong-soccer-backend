package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;

public record WithdrawResponse(String status, BigDecimal balance) {
}
