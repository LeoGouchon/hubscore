package com.leogouchon.hubscore.kicker_match_service.dto;

import java.time.Instant;

/**
 * One level of an achievement: its threshold and, once unlocked, the instant of the history when it was reached.
 */
public record KickerAchievementLevelResponseDTO(int level, int threshold, Instant unlockedAt) {
}
