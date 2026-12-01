package com.leogouchon.hubscore.kicker_match_service.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;

public record KickerSeason(int year, int quarter) {

    public static KickerSeason of(Timestamp date) {
        // Uses the JVM time zone, not Europe/Paris: known gap listed in docs/tech-debt.md.
        LocalDateTime dateTime = date.toLocalDateTime();
        return new KickerSeason(dateTime.getYear(), (dateTime.getMonthValue() - 1) / 3 + 1);
    }
}
