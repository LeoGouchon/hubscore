package com.leogouchon.hubscore.kicker_match_service.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Achievement of a player: its current value and the date each of its levels was unlocked.
 */
@Getter
@Entity
@Table(name = "kicker_player_achievements")
public class KickerPlayerAchievements {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "UUID", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "player_id", updatable = false, nullable = false)
    private UUID playerId;

    @Column(name = "achievement_code", length = 64, updatable = false, nullable = false)
    private String achievementCode;

    @Column(name = "current_value")
    private Integer currentValue;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(
            name = "kicker_player_achievement_levels",
            joinColumns = @JoinColumn(name = "player_achievement_id")
    )
    @MapKeyColumn(name = "level")
    @Column(name = "unlocked_at", nullable = false)
    private Map<Integer, Instant> unlockedLevels = new HashMap<>();

    protected KickerPlayerAchievements() {
    }

    public KickerPlayerAchievements(UUID playerId, String achievementCode) {
        if (playerId == null) {
            throw new IllegalArgumentException("Player is required");
        }
        if (achievementCode == null || achievementCode.isBlank()) {
            throw new IllegalArgumentException("Achievement code is required");
        }
        this.playerId = playerId;
        this.achievementCode = achievementCode;
    }

    /**
     * Aligns the stored value and levels with a fresh evaluation.
     *
     * @return {@code true} if something changed, {@code false} if the evaluation matches what is stored
     */
    public boolean applyEvaluation(Integer currentValue, Map<Integer, Instant> unlockedLevels) {
        unlockedLevels.forEach((level, unlockedAt) -> {
            if (level == null || level < 1) {
                throw new IllegalArgumentException("Achievement level must be at least 1");
            }
            if (unlockedAt == null) {
                throw new IllegalArgumentException("Achievement level must have an unlock date");
            }
        });
        if (Objects.equals(this.currentValue, currentValue) && this.unlockedLevels.equals(unlockedLevels)) {
            return false;
        }
        this.currentValue = currentValue;
        this.unlockedLevels.clear();
        this.unlockedLevels.putAll(unlockedLevels);
        return true;
    }

    /**
     * @return the highest unlocked level, {@code 0} if none
     */
    public int level() {
        return unlockedLevels.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    public Map<Integer, Instant> getUnlockedLevels() {
        return Collections.unmodifiableMap(unlockedLevels);
    }
}
