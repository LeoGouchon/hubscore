package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.PlayerMatchHistoryProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.SeasonPodiumProjection;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementEvaluationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerSeason;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementCatalog;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementProgress;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayedMatch;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayerHistory;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PodiumFinish;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.leogouchon.hubscore.kicker_match_service.service.KickerEloVisibilityRules.MIN_RANKED_MATCHES;

@Service
public class KickerAchievementEvaluationServiceDefault implements KickerAchievementEvaluationService {
    private final KickerMatchRepository matchRepository;
    private final KickerEloRepository eloRepository;
    private final KickerEloSeasonalRepository eloSeasonalRepository;
    private final KickerPlayerAchievementRepository achievementRepository;
    private final AchievementCatalog catalog;
    private final Clock clock;

    public KickerAchievementEvaluationServiceDefault(KickerMatchRepository matchRepository,
                                                     KickerEloRepository eloRepository,
                                                     KickerEloSeasonalRepository eloSeasonalRepository,
                                                     KickerPlayerAchievementRepository achievementRepository,
                                                     AchievementCatalog catalog,
                                                     Clock clock) {
        this.matchRepository = matchRepository;
        this.eloRepository = eloRepository;
        this.eloSeasonalRepository = eloSeasonalRepository;
        this.achievementRepository = achievementRepository;
        this.catalog = catalog;
        this.clock = clock;
    }

    // Called after the match commit: must not join the committed transaction, and its failure must not undo the match.
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void evaluatePlayers(Collection<UUID> playerIds) {
        if (playerIds.isEmpty()) {
            return;
        }
        Set<UUID> players = Set.copyOf(playerIds);
        Map<UUID, List<PodiumFinish>> podiums = lockAndLoadPodiums();
        evaluate(players, podiums, eloRepository.findMatchHistoryByPlayerIdIn(players),
                achievementRepository.findAllByPlayerIdIn(players));
    }

    @Override
    @Transactional
    public void evaluateAllPlayers() {
        Map<UUID, List<PodiumFinish>> podiums = lockAndLoadPodiums();
        List<PlayerMatchHistoryProjection> history = eloRepository.findAllMatchHistory();
        List<KickerPlayerAchievements> achievements = achievementRepository.findAll();
        Set<UUID> players = new HashSet<>();
        history.forEach(row -> players.add(row.getPlayerId()));
        achievements.forEach(achievement -> players.add(achievement.getPlayerId()));
        evaluate(players, podiums, history, achievements);
    }

    @Override
    @Transactional
    public void evaluateLastFinishedSeasonPodium() {
        Map<UUID, List<PodiumFinish>> podiums = lockAndLoadPodiums();
        KickerSeason lastFinishedSeason = KickerSeason.of(clock.instant()).previous();
        Set<UUID> players = podiums.entrySet().stream()
                .filter(entry -> entry.getValue().stream()
                        .anyMatch(finish -> finish.season().equals(lastFinishedSeason)))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        if (players.isEmpty()) {
            return;
        }
        evaluate(players, podiums, eloRepository.findMatchHistoryByPlayerIdIn(players),
                achievementRepository.findAllByPlayerIdIn(players));
    }

    private Map<UUID, List<PodiumFinish>> lockAndLoadPodiums() {
        // Achievement writes wait for a running correction, like match writes.
        matchRepository.lockForEloRecalculation();
        KickerSeason currentSeason = KickerSeason.of(clock.instant());
        return eloSeasonalRepository.findSeasonPodiums(currentSeason.start(), MIN_RANKED_MATCHES).stream()
                .collect(Collectors.groupingBy(
                        SeasonPodiumProjection::getPlayerId,
                        Collectors.mapping(KickerAchievementEvaluationServiceDefault::toPodiumFinish,
                                Collectors.toList())
                ));
    }

    private void evaluate(Set<UUID> playerIds,
                          Map<UUID, List<PodiumFinish>> podiums,
                          List<PlayerMatchHistoryProjection> historyRows,
                          List<KickerPlayerAchievements> storedAchievements) {
        Map<UUID, List<PlayedMatch>> matchesByPlayer = historyRows.stream()
                .collect(Collectors.groupingBy(
                        PlayerMatchHistoryProjection::getPlayerId,
                        Collectors.mapping(PlayedMatch::from, Collectors.toList())
                ));
        Map<UUID, Map<String, KickerPlayerAchievements>> achievementsByPlayer = storedAchievements.stream()
                .collect(Collectors.groupingBy(
                        KickerPlayerAchievements::getPlayerId,
                        Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity())
                ));

        List<KickerPlayerAchievements> created = new ArrayList<>();
        List<KickerPlayerAchievements> removed = new ArrayList<>();
        for (UUID playerId : playerIds) {
            PlayerHistory history = new PlayerHistory(
                    playerId,
                    matchesByPlayer.getOrDefault(playerId, List.of()),
                    podiums.getOrDefault(playerId, List.of())
            );
            Map<String, KickerPlayerAchievements> stored = achievementsByPlayer.getOrDefault(playerId, Map.of());
            for (AchievementRule rule : catalog.rules()) {
                KickerPlayerAchievements achievement = stored.get(rule.code());
                if (achievement == null) {
                    achievement = new KickerPlayerAchievements(playerId, rule.code());
                    created.add(achievement);
                }
                AchievementProgress progress = rule.measure(history);
                achievement.applyEvaluation(progress.currentValue(), progress.unlockedLevels(rule.thresholds()));
            }
            stored.values().stream()
                    .filter(achievement -> !catalog.contains(achievement.getAchievementCode()))
                    .forEach(removed::add);
        }

        if (!created.isEmpty()) {
            achievementRepository.saveAll(created);
        }
        if (!removed.isEmpty()) {
            achievementRepository.deleteAll(removed);
        }
    }

    private static PodiumFinish toPodiumFinish(SeasonPodiumProjection row) {
        KickerSeason season = new KickerSeason(row.getSeasonYear(), row.getSeasonQuarter());
        return new PodiumFinish(season, row.getPlace(), season.end());
    }
}
