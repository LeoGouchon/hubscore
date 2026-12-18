package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementEvaluationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerWinChanceService;
import com.leogouchon.hubscore.kicker_match_service.service.PlayerMatchFactsViewService;
import com.leogouchon.hubscore.player_service.entity.Players;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
public class KickerEloRecalculationServiceDefault implements KickerEloRecalculationService {
    private final KickerMatchRepository matchRepository;
    private final List<KickerEloService> eloServices;
    private final PlayerMatchFactsViewService playerMatchFactsViewService;
    private final KickerAchievementEvaluationService achievementEvaluationService;
    private final KickerWinChanceService winChanceService;

    public KickerEloRecalculationServiceDefault(KickerMatchRepository matchRepository,
                                                List<KickerEloService> eloServices,
                                                PlayerMatchFactsViewService playerMatchFactsViewService,
                                                KickerAchievementEvaluationService achievementEvaluationService,
                                                KickerWinChanceService winChanceService) {
        this.matchRepository = matchRepository;
        this.eloServices = eloServices;
        this.playerMatchFactsViewService = playerMatchFactsViewService;
        this.achievementEvaluationService = achievementEvaluationService;
        this.winChanceService = winChanceService;
    }

    @Override
    @Transactional
    public void recalculateElo() {
        matchRepository.lockForEloRecalculation();
        List<KickerMatches> matches = matchRepository.getAllByOrderByCreatedAtAsc();
        eloServices.forEach(eloService -> eloService.recalculateAll(matches));
        winChanceService.recalculateAll();
        achievementEvaluationService.evaluateAllPlayers();
        playerMatchFactsViewService.refreshAfterCommit();
    }

    @Override
    @Transactional
    public void handleMatchCreated(KickerMatches match) {
        Set<UUID> playerIds = Stream.of(match.getPlayer1A(), match.getPlayer2A(), match.getPlayer1B(),
                        match.getPlayer2B())
                .filter(Objects::nonNull)
                .map(Players::getId)
                .collect(Collectors.toSet());
        eloServices.forEach(eloService -> eloService.calculateElo(match));
        winChanceService.calculateWinChance(match);
        // Registered before the view refresh, whose failure would interrupt the callbacks registered after it.
        evaluatePlayersAfterCommit(match.getId(), playerIds);
        playerMatchFactsViewService.refreshAfterCommit();
    }

    @Override
    @Transactional
    public void recalculateWinChances() {
        matchRepository.lockForEloRecalculation();
        winChanceService.recalculateAll();
    }

    private void evaluatePlayersAfterCommit(UUID matchId, Set<UUID> playerIds) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            evaluatePlayers(matchId, playerIds);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evaluatePlayers(matchId, playerIds);
            }
        });
    }

    // The match is committed: a failure is repaired by the next evaluation of these players, never undone here.
    private void evaluatePlayers(UUID matchId, Set<UUID> playerIds) {
        try {
            achievementEvaluationService.evaluatePlayers(playerIds);
        } catch (RuntimeException e) {
            log.error("Achievement evaluation failed after match {} for players {}", matchId, playerIds, e);
        }
    }
}
