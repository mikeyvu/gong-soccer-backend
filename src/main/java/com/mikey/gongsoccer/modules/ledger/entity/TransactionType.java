package com.mikey.gongsoccer.modules.ledger.entity;

// Adding a value: TransactionTypeConstraint updates the check constraint existing databases have.
// Expenses join this list with task 6E
public enum TransactionType {
    GAME_FEE,
    GAME_REFUND,
    // Real money the captain gave back to a player: lowers the balance and the team fund
    PLAYER_PAYBACK,
    // An approved top-up: raises the balance and the team fund
    TOP_UP
}
