package com.mikey.gongsoccer.modules.ledger.dto;

import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ExpenseType {
    PITCH_FEE(TransactionType.PITCH_FEE),
    EQUIPMENT(TransactionType.EQUIPMENT);

    private final TransactionType transactionType;
}
