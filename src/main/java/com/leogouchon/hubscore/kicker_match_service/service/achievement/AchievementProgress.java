package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of a rule: the current value ({@code null} while the value does not exist yet) and the steps of the value, in
 * chronological order and with non-decreasing values.
 */
public record AchievementProgress(Integer currentValue, List<AchievementStep> steps) {

    public AchievementProgress {
        steps = List.copyOf(steps);
    }

    /**
     * @return for each unlocked level (from 1), the instant of the first step whose value reaches its threshold
     */
    public Map<Integer, Instant> unlockedLevels(List<Integer> thresholds) {
        Map<Integer, Instant> levels = new HashMap<>();
        for (int index = 0; index < thresholds.size(); index++) {
            int level = index + 1;
            int threshold = thresholds.get(index);
            steps.stream()
                    .filter(step -> step.value() >= threshold)
                    .findFirst()
                    .ifPresent(step -> levels.put(level, step.reachedAt()));
        }
        return levels;
    }
}
