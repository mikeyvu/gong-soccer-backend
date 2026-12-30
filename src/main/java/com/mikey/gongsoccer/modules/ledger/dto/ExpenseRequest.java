package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseRequest(ExpenseType type, BigDecimal amount, LocalDate spentOn, String note) {
}
