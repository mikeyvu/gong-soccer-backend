package com.mikey.gongsoccer.modules.game.entity;

import java.math.BigDecimal;

// Not stored: it follows from what the player has paid and whether the captain has confirmed the game
public enum FeeStatus {
    // Nothing held or paid
    NONE,
    // Taken from the balance, waiting for the captain to confirm who played
    PENDING,
    FINAL;

    public static FeeStatus of(BigDecimal feeCharged, GameEntity game) {
        if (feeCharged == null || feeCharged.signum() <= 0) {
            return NONE;
        }
        return game.getConfirmedAt() == null ? PENDING : FINAL;
    }
}
