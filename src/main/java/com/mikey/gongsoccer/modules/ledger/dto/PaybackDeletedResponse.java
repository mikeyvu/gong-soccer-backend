package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;

public record PaybackDeletedResponse(Long userId, BigDecimal balance, BigDecimal fundBalance) {
}
