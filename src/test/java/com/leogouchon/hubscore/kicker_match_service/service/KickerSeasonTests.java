package com.leogouchon.hubscore.kicker_match_service.service;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class KickerSeasonTests {

    @Test
    void should_return_first_quarter_when_date_is_march_31() {
        Timestamp date = Timestamp.valueOf(LocalDateTime.of(2026, 3, 31, 23, 59));

        assertThat(KickerSeason.of(date)).isEqualTo(new KickerSeason(2026, 1));
    }

    @Test
    void should_return_second_quarter_when_date_is_april_1() {
        Timestamp date = Timestamp.valueOf(LocalDateTime.of(2026, 4, 1, 0, 0));

        assertThat(KickerSeason.of(date)).isEqualTo(new KickerSeason(2026, 2));
    }

    @Test
    void should_return_fourth_quarter_when_date_is_in_december() {
        Timestamp date = Timestamp.valueOf(LocalDateTime.of(2026, 12, 15, 12, 0));

        assertThat(KickerSeason.of(date)).isEqualTo(new KickerSeason(2026, 4));
    }

    @Test
    void should_start_second_quarter_on_april_first_at_midnight() {
        assertThat(new KickerSeason(2026, 2).start()).isEqualTo(LocalDateTime.of(2026, 4, 1, 0, 0));
    }

    @Test
    void should_end_season_at_start_of_next_one() {
        Instant end = new KickerSeason(2026, 4).end();

        assertThat(end).isEqualTo(LocalDateTime.of(2027, 1, 1, 0, 0).atZone(ZoneId.systemDefault()).toInstant());
        assertThat(KickerSeason.of(end)).isEqualTo(new KickerSeason(2027, 1));
        assertThat(KickerSeason.of(end.minusNanos(1))).isEqualTo(new KickerSeason(2026, 4));
    }

    @Test
    void should_change_year_between_fourth_and_first_quarter() {
        assertThat(new KickerSeason(2026, 4).next()).isEqualTo(new KickerSeason(2027, 1));
        assertThat(new KickerSeason(2027, 1).previous()).isEqualTo(new KickerSeason(2026, 4));
        assertThat(new KickerSeason(2026, 2).next()).isEqualTo(new KickerSeason(2026, 3));
        assertThat(new KickerSeason(2026, 2).previous()).isEqualTo(new KickerSeason(2026, 1));
    }

    @Test
    void should_find_same_season_from_instant_and_timestamp() {
        LocalDateTime lastMinuteOfMarch = LocalDateTime.of(2026, 3, 31, 23, 59);
        Instant instant = lastMinuteOfMarch.atZone(ZoneId.systemDefault()).toInstant();

        assertThat(KickerSeason.of(instant)).isEqualTo(KickerSeason.of(Timestamp.valueOf(lastMinuteOfMarch)));
        assertThat(KickerSeason.of(instant)).isEqualTo(new KickerSeason(2026, 1));
    }
}
