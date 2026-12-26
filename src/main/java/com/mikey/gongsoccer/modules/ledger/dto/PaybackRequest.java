package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaybackRequest(BigDecimal amount, LocalDate paidOn, String note) {
}
