package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
