package com.mikey.gongsoccer.modules.ledger.dto;

// What one entry on the Transactions screen is. GAME_FEES covers a whole confirmed game.
public enum MoneyKind {
    TOP_UP,
    PLAYER_PAYBACK,
    PITCH_FEE,
    EQUIPMENT,
    GAME_FEES,
    REFUND
}
