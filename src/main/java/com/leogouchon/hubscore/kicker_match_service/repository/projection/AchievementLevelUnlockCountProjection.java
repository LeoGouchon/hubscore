package com.leogouchon.hubscore.kicker_match_service.repository.projection;

/**
 * Number of players who unlocked a level of an achievement.
 */
public interface AchievementLevelUnlockCountProjection {
    String getAchievementCode();

    Integer getLevel();

    Long getPlayerCount();
}
