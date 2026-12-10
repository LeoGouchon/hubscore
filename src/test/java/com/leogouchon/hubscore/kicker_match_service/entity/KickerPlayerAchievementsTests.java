package com.leogouchon.hubscore.kicker_match_service.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KickerPlayerAchievementsTests {
    private static final Instant FIRST = Instant.parse("2025-03-04T12:31:00Z");
    private static final Instant SECOND = Instant.parse("2025-06-18T17:02:00Z");

    private final KickerPlayerAchievements achievement = new KickerPlayerAchievements(UUID.randomUUID(), "WINS");

    @Test
    void should_store_value_and_levels_when_evaluation_is_applied() {
        boolean changed = achievement.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));

        assertThat(changed).isTrue();
        assertThat(achievement.getCurrentValue()).isEqualTo(37);
        assertThat(achievement.getUnlockedLevels()).containsExactlyInAnyOrderEntriesOf(Map.of(1, FIRST, 2, SECOND));
        assertThat(achievement.level()).isEqualTo(2);
    }

    @Test
    void should_return_false_when_evaluation_is_identical() {
        achievement.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));

        boolean changed = achievement.applyEvaluation(37, Map.of(1, FIRST, 2, SECOND));

        assertThat(changed).isFalse();
        assertThat(achievement.getUnlockedLevels()).containsExactlyInAnyOrderEntriesOf(Map.of(1, FIRST, 2, SECOND));
    }

    @Test
    void should_remove_level_when_no_longer_unlocked() {
        achievement.applyEvaluation(100, Map.of(1, FIRST, 2, SECOND));

        boolean changed = achievement.applyEvaluation(99, Map.of(1, FIRST));

        assertThat(changed).isTrue();
        assertThat(achievement.getCurrentValue()).isEqualTo(99);
        assertThat(achievement.getUnlockedLevels()).containsOnlyKeys(1);
        assertThat(achievement.level()).isEqualTo(1);
    }

    @Test
    void should_return_level_zero_when_no_level_is_unlocked() {
        achievement.applyEvaluation(3, Map.of());

        assertThat(achievement.level()).isZero();
        assertThat(achievement.getUnlockedLevels()).isEmpty();
    }

    @Test
    void should_reject_level_below_one_or_missing_date() {
        Map<Integer, Instant> missingDate = new HashMap<>();
        missingDate.put(1, null);

        assertThatThrownBy(() -> achievement.applyEvaluation(10, Map.of(0, FIRST)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> achievement.applyEvaluation(10, missingDate))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(achievement.getCurrentValue()).isNull();
    }

    @Test
    void should_reject_missing_player_or_code() {
        UUID playerId = UUID.randomUUID();

        assertThatThrownBy(() -> new KickerPlayerAchievements(null, "WINS"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KickerPlayerAchievements(playerId, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KickerPlayerAchievements(playerId, " "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
