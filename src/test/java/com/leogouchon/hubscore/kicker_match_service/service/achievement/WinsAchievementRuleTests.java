package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static com.leogouchon.hubscore.testutil.TestPlayedMatches.playedMatch;
import static org.assertj.core.api.Assertions.assertThat;

class WinsAchievementRuleTests {
    private static final UUID PLAYER = UUID.randomUUID();

    private final WinsAchievementRule rule = new WinsAchievementRule();

    @Test
    void should_date_level_one_from_tenth_win_when_losses_are_interleaved() {
        // Wins on even days: the 10th win is played on day 20, among 21 matches.
        List<PlayedMatch> matches = IntStream.rangeClosed(1, 21)
                .mapToObj(day -> playedMatch(day, day % 2 == 0, null, 1500))
                .toList();

        AchievementProgress progress = rule.measure(new PlayerHistory(PLAYER, matches, List.of()));

        assertThat(progress.currentValue()).isEqualTo(10);
        assertThat(progress.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(20)));
    }

    @Test
    void should_return_zero_when_every_match_is_lost() {
        List<PlayedMatch> matches = IntStream.rangeClosed(1, 12)
                .mapToObj(day -> playedMatch(day, false, null, 1500))
                .toList();

        AchievementProgress progress = rule.measure(new PlayerHistory(PLAYER, matches, List.of()));

        assertThat(progress.currentValue()).isZero();
        assertThat(progress.unlockedLevels(rule.thresholds())).isEmpty();
    }
}
