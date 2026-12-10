package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static com.leogouchon.hubscore.testutil.TestPlayedMatches.playedMatch;
import static org.assertj.core.api.Assertions.assertThat;

class MatchesPlayedAchievementRuleTests {
    private static final UUID PLAYER = UUID.randomUUID();

    private final MatchesPlayedAchievementRule rule = new MatchesPlayedAchievementRule();

    @Test
    void should_date_level_one_from_tenth_match() {
        AchievementProgress nineMatches = rule.measure(history(9));
        AchievementProgress tenMatches = rule.measure(history(10));

        assertThat(nineMatches.currentValue()).isEqualTo(9);
        assertThat(nineMatches.unlockedLevels(rule.thresholds())).isEmpty();
        assertThat(tenMatches.currentValue()).isEqualTo(10);
        assertThat(tenMatches.unlockedLevels(rule.thresholds())).isEqualTo(Map.of(1, at(10)));
    }

    @Test
    void should_return_zero_when_no_match() {
        AchievementProgress progress = rule.measure(PlayerHistory.empty(PLAYER));

        assertThat(progress.currentValue()).isZero();
        assertThat(progress.unlockedLevels(rule.thresholds())).isEmpty();
    }

    // Singles and doubles, won and lost: every match counts.
    private static PlayerHistory history(int matches) {
        List<PlayedMatch> played = IntStream.rangeClosed(1, matches)
                .mapToObj(day -> playedMatch(day, day % 2 == 0, day % 3 == 0 ? UUID.randomUUID() : null, 1500))
                .toList();
        return new PlayerHistory(PLAYER, played, List.of());
    }
}
