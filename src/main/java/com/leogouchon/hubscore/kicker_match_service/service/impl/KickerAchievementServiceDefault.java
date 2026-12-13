package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.AchievementLevelUnlockCountProjection;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementService;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementCatalog;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementUnlockRatios;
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
    private final KickerEloRepository eloRepository;
    private final AchievementCatalog catalog;

    public KickerAchievementServiceDefault(PlayerService playerService,
                                           KickerPlayerAchievementRepository achievementRepository,
                                           KickerEloRepository eloRepository,
                                           AchievementCatalog catalog) {
        this.playerService = playerService;
        this.achievementRepository = achievementRepository;
        this.eloRepository = eloRepository;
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
        AchievementUnlockRatios ratios = loadUnlockRatios();
        return catalog.rules().stream()
                .map(rule -> toResponse(rule, stored.get(rule.code()), playerId, ratios))
                .toList();
    }

    private AchievementUnlockRatios loadUnlockRatios() {
        Map<String, Map<Integer, Long>> unlockedPlayerCounts = achievementRepository
                .countUnlockedPlayersByCodeAndLevel().stream()
                .collect(Collectors.groupingBy(
                        AchievementLevelUnlockCountProjection::getAchievementCode,
                        Collectors.toMap(AchievementLevelUnlockCountProjection::getLevel,
                                AchievementLevelUnlockCountProjection::getPlayerCount)
                ));
        return new AchievementUnlockRatios(eloRepository.countPlayersWithMatch(), unlockedPlayerCounts);
    }

    private static KickerAchievementResponseDTO toResponse(AchievementRule rule, KickerPlayerAchievements achievement,
                                                           UUID playerId, AchievementUnlockRatios ratios) {
        if (achievement == null) {
            // Not evaluated yet (no match since the rule was added): the value of a player without history.
            Integer emptyValue = rule.measure(PlayerHistory.empty(playerId)).currentValue();
            return KickerAchievementResponseDTO.of(rule.code(), rule.thresholds(), emptyValue, Map.of(),
                    level -> ratios.ratio(rule.code(), level));
        }
        return KickerAchievementResponseDTO.of(rule.code(), rule.thresholds(), achievement.getCurrentValue(),
                achievement.getUnlockedLevels(), level -> ratios.ratio(rule.code(), level));
    }
}
