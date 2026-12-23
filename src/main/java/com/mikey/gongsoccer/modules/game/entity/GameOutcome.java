package com.mikey.gongsoccer.modules.game.entity;

// How a past game ended for one team member. Not stored: GameRepository.findPastGames filters by the same rule.
public enum GameOutcome {
    // Had a spot. A game the captain hasn't confirmed yet counts as played.
    PLAYED,
    NO_SHOW,
    // Never signed up, withdrew, or only waited
    NOT_JOINED;

    // registration: the member's REGISTERED row for the game, or null without one
    public static GameOutcome of(GameRegistrationEntity registration) {
        if (registration == null) {
            return NOT_JOINED;
        }
        return registration.getAttendance() == Attendance.NO_SHOW ? NO_SHOW : PLAYED;
    }
}
