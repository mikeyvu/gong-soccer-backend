package com.mikey.gongsoccer.modules.ledger.entity;

// Adding a value: TransactionTypeConstraint updates the check constraint existing databases have.
// Top-ups and expenses join this list when the transaction history is built (phase 6)
public enum TransactionType {
    GAME_FEE,
    GAME_REFUND,
    // Real money the captain gave back to a player: lowers the balance and the team fund
    PLAYER_PAYBACK
}
