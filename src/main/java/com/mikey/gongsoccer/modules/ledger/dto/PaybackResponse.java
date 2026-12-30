package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// balance and fundBalance are the values after the payback
public record PaybackResponse(Long id, Long userId, BigDecimal amount, LocalDate paidOn, String note,
                              BigDecimal balance, BigDecimal fundBalance) {
}
