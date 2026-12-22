package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.AchievementLevelUnlockCountProjection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface KickerPlayerAchievementRepository extends JpaRepository<KickerPlayerAchievements, UUID> {

    @EntityGraph(attributePaths = "unlockedLevels")
    List<KickerPlayerAchievements> findAllByPlayerIdIn(Collection<UUID> playerIds);

    @Override
    @EntityGraph(attributePaths = "unlockedLevels")
    List<KickerPlayerAchievements> findAll();

    // One aggregate per (player, code) and one row per unlocked level: each row counted is one player.
    @Query("""
            SELECT a.achievementCode AS achievementCode,
                   KEY(l) AS level,
                   COUNT(a) AS playerCount
            FROM KickerPlayerAchievements a
            JOIN a.unlockedLevels l
            GROUP BY a.achievementCode, KEY(l)
            """)
    List<AchievementLevelUnlockCountProjection> countUnlockedPlayersByCodeAndLevel();
}
