package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.common.MoneyAmounts;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

// What a captain types when recording money by hand (a payback or an expense), checked and tidied
record HandEntry(BigDecimal amount, LocalDate date, String note) {
    private static final int MAX_NOTE_LENGTH = 100;

    static HandEntry of(BigDecimal amount, LocalDate date, String note) {
        MoneyAmounts.validate(amount);
        return new HandEntry(amount.setScale(2, RoundingMode.UNNECESSARY), checkDate(date), checkNote(note));
    }

    // Today, where the team is, when left out
    private static LocalDate checkDate(LocalDate requested) {
        LocalDate today = LocalDate.now(GameTime.TEAM_ZONE);
        if (requested == null) {
            return today;
        }
        if (requested.isAfter(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date can't be in the future");
        }
        return requested;
    }

    private static String checkNote(String requested) {
        if (requested == null || requested.isBlank()) {
            return null;
        }
        String note = requested.strip();
        if (note.length() > MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Note can have at most " + MAX_NOTE_LENGTH + " characters");
        }
        return note;
    }
}
