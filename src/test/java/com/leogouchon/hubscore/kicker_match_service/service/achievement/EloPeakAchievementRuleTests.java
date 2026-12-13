package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static com.leogouchon.hubscore.testutil.TestPlayedMatches.playedMatch;
import static org.assertj.core.api.Assertions.assertThat;

class EloPeakAchievementRuleTests {
    private static final UUID PLAYER = UUID.randomUUID();

    private final EloPeakAchievementRule rule = new EloPeakAchievementRule();

    @Test
    void should_ignore_elo_before_tenth_match() {
        int[] elos = {1510, 1530, 1560, 1580, 1600, 1580, 1570, 1560, 1550, 1540};

        AchievementProgress progress = rule.measure(history(elos));

        assertThat(progress.currentValue()).isEqualTo(1540);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEmpty();
    }

    @Test
    void should_date_level_from_tenth_match_when_threshold_already_exceeded() {
        int[] elos = {1510, 1520, 1530, 1540, 1550, 1560, 1570, 1580, 1570, 1560};

        AchievementProgress progress = rule.measure(history(elos));

        assertThat(progress.currentValue()).isEqualTo(1560);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(10)));
    }

    @Test
    void should_date_level_from_first_match_reaching_threshold_after_tenth() {
        int[] elos = {1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1540, 1555, 1552};

        AchievementProgress progress = rule.measure(history(elos));

        assertThat(progress.currentValue()).isEqualTo(1555);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(12)));
    }

    @Test
    void should_keep_peak_when_elo_goes_down() {
        int[] elos = {1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1500, 1620, 1580, 1490};

        AchievementProgress progress = rule.measure(history(elos));

        assertThat(progress.currentValue()).isEqualTo(1620);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(11), 2, at(11)));
    }

    @Test
    void should_return_null_value_when_less_than_ten_matches() {
        int[] elos = {1600, 1650, 1700, 1750, 1800, 1850, 1900, 1950, 2000};

        AchievementProgress progress = rule.measure(history(elos));

        assertThat(progress.currentValue()).isNull();
        assertThat(progress.unlockedLevels(rule.thresholds())).isEmpty();
    }

    // One match a day from day 1, with the given global ELO after each match.
    private static PlayerHistory history(int... elos) {
        List<PlayedMatch> matches = new ArrayList<>();
        for (int index = 0; index < elos.length; index++) {
            matches.add(playedMatch(index + 1, true, null, elos[index]));
        }
        return new PlayerHistory(PLAYER, matches, List.of());
    }
}
