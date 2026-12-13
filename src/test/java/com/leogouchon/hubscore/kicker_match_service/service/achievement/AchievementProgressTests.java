package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static org.assertj.core.api.Assertions.assertThat;

class AchievementProgressTests {

    @Test
    void should_unlock_level_when_value_equals_threshold() {
        AchievementProgress progress = new AchievementProgress(10, List.of(
                new AchievementStep(at(1), 9),
                new AchievementStep(at(2), 10)
        ));

        assertThat(progress.unlockedLevels(List.of(10, 50))).isEqualTo(Map.of(1, at(2)));
    }

    @Test
    void should_date_each_level_from_first_step_reaching_its_threshold() {
        AchievementProgress progress = new AchievementProgress(5, List.of(
                new AchievementStep(at(1), 1),
                new AchievementStep(at(2), 2),
                new AchievementStep(at(3), 3),
                new AchievementStep(at(4), 4),
                new AchievementStep(at(5), 5)
        ));

        assertThat(progress.unlockedLevels(List.of(2, 4, 6))).isEqualTo(Map.of(1, at(2), 2, at(4)));
    }

    @Test
    void should_date_two_levels_from_same_step_when_value_jumps_over_both() {
        AchievementProgress progress = new AchievementProgress(1650, List.of(
                new AchievementStep(at(1), 1500),
                new AchievementStep(at(2), 1650)
        ));

        assertThat(progress.unlockedLevels(List.of(1550, 1600, 1700))).isEqualTo(Map.of(1, at(2), 2, at(2)));
    }

    @Test
    void should_return_no_level_when_no_step_reaches_first_threshold() {
        AchievementProgress progress = new AchievementProgress(9, List.of(new AchievementStep(at(1), 9)));

        assertThat(progress.unlockedLevels(List.of(10, 50))).isEmpty();
        assertThat(new AchievementProgress(null, List.of()).unlockedLevels(List.of(10))).isEmpty();
    }
}
