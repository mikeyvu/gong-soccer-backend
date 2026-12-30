package com.mikey.gongsoccer.modules.ledger.repository;

import com.mikey.gongsoccer.modules.ledger.dto.MoneyKind;
import com.mikey.gongsoccer.modules.ledger.dto.RefundReason;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record MoneyEntryRow(
        String id,
        MoneyKind kind,
        BigDecimal amount,
        LocalDate date,
        Instant occurredAt,
        String playerName,
        Long gameId,
        String location,
        RefundReason refundReason,
        String note,
        Long paybackId,
        Long expenseId) {
}
