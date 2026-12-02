package com.mikey.gongsoccer.modules.game.entity;

// Stored status. PLAYED isn't stored: a SCHEDULED game whose startsAt has passed is shown as PLAYED.
public enum GameStatus {
    SCHEDULED,
    CANCELLED
}
