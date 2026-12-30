package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

// amount is always positive; kind says which way the money moved.
// date: the day the captain entered, otherwise the day of occurredAt in the team's time zone.
// people: who paid (GAME_FEES) or got money back (GAME_CANCELLED), empty for the rest.
public record TransactionResponse(
        String id,
        MoneyKind kind,
        BigDecimal amount,
        LocalDate date,
        OffsetDateTime occurredAt,
        String playerName,
        String location,
        RefundReason refundReason,
        String note,
        Long paybackId,
        Long expenseId,
        List<Person> people) {

    public record Person(Long userId, String name, BigDecimal amount, boolean noShow) {
    }
}
