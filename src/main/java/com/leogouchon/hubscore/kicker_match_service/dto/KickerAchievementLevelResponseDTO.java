package com.leogouchon.hubscore.kicker_match_service.dto;

import java.time.Instant;

/**
 * One level of an achievement: its threshold, once unlocked the instant of the history when it was reached, and the
 * share of players with a match who unlocked it (between 0 and 1).
 */
public record KickerAchievementLevelResponseDTO(int level, int threshold, Instant unlockedAt, double unlockedRatio) {
}
