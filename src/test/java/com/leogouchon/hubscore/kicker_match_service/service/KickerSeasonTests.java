package com.leogouchon.hubscore.kicker_match_service.service;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.LocalDateTime;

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
}
