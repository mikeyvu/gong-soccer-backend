package com.mikey.gongsoccer.modules.ledger.dto;

import lombok.Getter;

// The filter on the Transactions screen
@Getter
public enum MoneyFilter {
    MONEY_IN(MoneyKind.TOP_UP),
    MONEY_OUT(MoneyKind.PLAYER_PAYBACK),
    GAME_FEES(MoneyKind.GAME_FEES),
    REFUNDS(MoneyKind.REFUND);

    private final MoneyKind kind;

    MoneyFilter(MoneyKind kind) {
        this.kind = kind;
    }
}
