package com.leogouchon.hubscore.kicker_match_service.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

// Seasons are cut in the JVM time zone, not Europe/Paris: known gap listed in docs/tech-debt.md.
public record KickerSeason(int year, int quarter) {

    public static KickerSeason of(Timestamp date) {
        return of(date.toLocalDateTime());
    }

    public static KickerSeason of(Instant instant) {
        return of(LocalDateTime.ofInstant(instant, ZoneId.systemDefault()));
    }

    private static KickerSeason of(LocalDateTime dateTime) {
        return new KickerSeason(dateTime.getYear(), (dateTime.getMonthValue() - 1) / 3 + 1);
    }

    /**
     * @return the first day of the season at midnight, as stored in {@code kicker_matches.created_at}
     */
    public LocalDateTime start() {
        return LocalDateTime.of(year, (quarter - 1) * 3 + 1, 1, 0, 0);
    }

    /**
     * @return the instant the season ends, which is the start of the next one
     */
    public Instant end() {
        return next().start().atZone(ZoneId.systemDefault()).toInstant();
    }

    public KickerSeason previous() {
        return quarter == 1 ? new KickerSeason(year - 1, 4) : new KickerSeason(year, quarter - 1);
    }

    public KickerSeason next() {
        return quarter == 4 ? new KickerSeason(year + 1, 1) : new KickerSeason(year, quarter + 1);
    }
}
