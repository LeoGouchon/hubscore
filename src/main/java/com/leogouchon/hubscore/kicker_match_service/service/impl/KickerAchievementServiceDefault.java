package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementService;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementCatalog;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayerHistory;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class KickerAchievementServiceDefault implements KickerAchievementService {
    private final PlayerService playerService;
    private final KickerPlayerAchievementRepository achievementRepository;
    private final AchievementCatalog catalog;

    public KickerAchievementServiceDefault(PlayerService playerService,
                                           KickerPlayerAchievementRepository achievementRepository,
                                           AchievementCatalog catalog) {
        this.playerService = playerService;
        this.achievementRepository = achievementRepository;
        this.catalog = catalog;
    }

    @Override
    @Transactional(readOnly = true)
    public List<KickerAchievementResponseDTO> getPlayerAchievements(UUID playerId) {
        if (playerService.getPlayer(playerId).isEmpty()) {
            throw new PlayerNotFoundException();
        }
        Map<String, KickerPlayerAchievements> stored = achievementRepository.findAllByPlayerIdIn(List.of(playerId))
                .stream()
                .collect(Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity()));
        return catalog.rules().stream()
                .map(rule -> toResponse(rule, stored.get(rule.code()), playerId))
                .toList();
    }

    private static KickerAchievementResponseDTO toResponse(AchievementRule rule, KickerPlayerAchievements achievement,
                                                           UUID playerId) {
        if (achievement == null) {
            // Not evaluated yet (no match since the rule was added): the value of a player without history.
            Integer emptyValue = rule.measure(PlayerHistory.empty(playerId)).currentValue();
            return KickerAchievementResponseDTO.of(rule.code(), rule.thresholds(), emptyValue, Map.of());
        }
        return KickerAchievementResponseDTO.of(rule.code(), rule.thresholds(), achievement.getCurrentValue(),
                achievement.getUnlockedLevels());
    }
}
