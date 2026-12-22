package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AchievementUnlockRatiosTests {
    private final AchievementUnlockRatios ratios = new AchievementUnlockRatios(28, Map.of("WINS", Map.of(1, 17L, 2, 12L)));

    @Test
    void should_divide_unlocked_players_by_players_with_match() {
        assertThat(ratios.ratio("WINS", 1)).isEqualTo(17d / 28);
        assertThat(ratios.ratio("WINS", 2)).isEqualTo(12d / 28);
    }

    @Test
    void should_return_zero_when_nobody_unlocked_level() {
        assertThat(ratios.ratio("WINS", 3)).isZero();
        assertThat(ratios.ratio("ELO_PEAK", 1)).isZero();
    }

    @Test
    void should_return_zero_when_no_player_has_match() {
        AchievementUnlockRatios empty = new AchievementUnlockRatios(0, Map.of());

        assertThat(empty.ratio("WINS", 1)).isZero();
    }
}
