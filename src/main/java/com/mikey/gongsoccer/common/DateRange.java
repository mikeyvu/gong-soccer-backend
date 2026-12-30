package com.mikey.gongsoccer.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

// A list's from and to filter, both inclusive. A missing end is left open.
public record DateRange(LocalDate first, LocalDate last) {
    private static final LocalDate MIN_DATE = LocalDate.of(1, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

    public static DateRange of(LocalDate from, LocalDate to) {
        LocalDate first = from == null ? MIN_DATE : from;
        LocalDate last = to == null ? MAX_DATE : to;
        if (first.isBefore(MIN_DATE) || first.isAfter(MAX_DATE) || last.isBefore(MIN_DATE) || last.isAfter(MAX_DATE)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates must be YYYY-MM-DD");
        }
        if (first.isAfter(last)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From can't be after to");
        }
        return new DateRange(first, last);
    }
}
