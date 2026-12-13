package com.leogouchon.hubscore.kicker_match_service.dto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * An achievement of a player: the highest unlocked level (0 if none), the current value ({@code null} while it does not
 * exist yet) and every level of the catalogue, unlocked or not.
 */
public record KickerAchievementResponseDTO(
        String code,
        int level,
        Integer currentValue,
        List<KickerAchievementLevelResponseDTO> levels
) {

    /**
     * @param unlockedRatio share of players who unlocked a level, by level number (from 1)
     */
    public static KickerAchievementResponseDTO of(String code, List<Integer> thresholds, Integer currentValue,
                                                  Map<Integer, Instant> unlockedLevels,
                                                  IntToDoubleFunction unlockedRatio) {
        List<KickerAchievementLevelResponseDTO> levels = new ArrayList<>();
        for (int index = 0; index < thresholds.size(); index++) {
            int level = index + 1;
            levels.add(new KickerAchievementLevelResponseDTO(level, thresholds.get(index), unlockedLevels.get(level),
                    unlockedRatio.applyAsDouble(level)));
        }
        int highestLevel = unlockedLevels.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
        return new KickerAchievementResponseDTO(code, highestLevel, currentValue, List.copyOf(levels));
    }
}
