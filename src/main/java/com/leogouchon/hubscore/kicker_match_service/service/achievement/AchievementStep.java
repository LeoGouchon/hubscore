package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.time.Instant;

/**
 * Value of an achievement reached at a given instant (the 10th win, a new ELO peak).
 */
public record AchievementStep(Instant reachedAt, int value) {
}
