package com.mikey.gongsoccer.modules.ledger.entity;

// Adding a value: TransactionTypeConstraint updates the check constraint existing databases have.
public enum TransactionType {
    GAME_FEE,
    GAME_REFUND,
    // Real money the captain gave back to a player: lowers the balance and the team fund
    PLAYER_PAYBACK,
    // An approved top-up: raises the balance and the team fund
    TOP_UP,
    // Expenses the captain paid from the team fund: they lower it and no player's balance
    PITCH_FEE,
    EQUIPMENT
}
