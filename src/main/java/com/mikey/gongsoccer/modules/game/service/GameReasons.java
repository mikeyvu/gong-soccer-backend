package com.mikey.gongsoccer.modules.game.service;

// 409 reasons sent as { "reason": ... }
public final class GameReasons {
    public static final String GAME_CLOSED = "GAME_CLOSED";
    public static final String FEE_LOCKED = "FEE_LOCKED";
    public static final String ALREADY_REGISTERED = "ALREADY_REGISTERED";
    public static final String INSUFFICIENT_BALANCE = "INSUFFICIENT_BALANCE";
    public static final String NOT_REGISTERED = "NOT_REGISTERED";
    public static final String GAME_NOT_PLAYED = "GAME_NOT_PLAYED";
    public static final String ALREADY_CONFIRMED = "ALREADY_CONFIRMED";

    private GameReasons() {
    }
}
