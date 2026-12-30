package com.mikey.gongsoccer.modules.ledger.dto;

public enum RefundReason {
    // Half the fee
    NO_SHOW,
    // Also for leaving the wait list
    WITHDREW,
    // Still on the wait list when the captain confirmed the game
    NO_SPOT,
    GAME_CANCELLED
}
