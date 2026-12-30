package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// fundBalance is the value after the expense
public record ExpenseResponse(Long id, ExpenseType type, BigDecimal amount, LocalDate spentOn, String note,
                              BigDecimal fundBalance) {
}
