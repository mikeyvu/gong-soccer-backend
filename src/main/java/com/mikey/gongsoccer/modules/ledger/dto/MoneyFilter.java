package com.mikey.gongsoccer.modules.ledger.dto;

import lombok.Getter;

import java.util.Set;

// The filter on the Transactions screen
@Getter
public enum MoneyFilter {
    MONEY_IN(MoneyKind.TOP_UP),
    MONEY_OUT(MoneyKind.PLAYER_PAYBACK, MoneyKind.PITCH_FEE, MoneyKind.EQUIPMENT),
    GAME_FEES(MoneyKind.GAME_FEES),
    REFUNDS(MoneyKind.REFUND);

    private final Set<MoneyKind> kinds;

    MoneyFilter(MoneyKind... kinds) {
        this.kinds = Set.of(kinds);
    }
}
