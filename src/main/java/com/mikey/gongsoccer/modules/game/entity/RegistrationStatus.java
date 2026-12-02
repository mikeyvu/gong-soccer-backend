package com.mikey.gongsoccer.modules.game.entity;

public enum RegistrationStatus {
    REGISTERED,
    WAITLISTED,
    // Was registered, then withdrew. Leaving the wait list without ever being registered deletes the row.
    WITHDRAWN
}
