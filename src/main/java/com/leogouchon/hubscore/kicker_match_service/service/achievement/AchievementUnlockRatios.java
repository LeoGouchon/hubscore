package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Share of players with at least one match who unlocked each level of each achievement, between 0 and 1. Zero when
 * nobody unlocked the level or when no player has a match.
 */
public record AchievementUnlockRatios(long playerCount, Map<String, Map<Integer, Long>> unlockedPlayerCounts) {

    public AchievementUnlockRatios {
        unlockedPlayerCounts = unlockedPlayerCounts.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> Map.copyOf(entry.getValue())));
    }

    public double ratio(String code, int level) {
        if (playerCount == 0) {
            return 0;
        }
        long unlocked = unlockedPlayerCounts.getOrDefault(code, Map.of()).getOrDefault(level, 0L);
        return (double) unlocked / playerCount;
    }
}
