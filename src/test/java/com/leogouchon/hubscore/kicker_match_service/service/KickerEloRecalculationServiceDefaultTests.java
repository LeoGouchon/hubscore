package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerEloRecalculationServiceDefault;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class KickerEloRecalculationServiceDefaultTests {
    private final Players a = TestPlayers.player(UUID.randomUUID());
    private final Players b = TestPlayers.player(UUID.randomUUID());
    private final Players c = TestPlayers.player(UUID.randomUUID());
    private final Players d = TestPlayers.player(UUID.randomUUID());
    private final KickerMatches doubles = TestKickerMatches.match(UUID.randomUUID(), a, b, c, d, 10, 6);

    private KickerMatchRepository matchRepository;
    private KickerEloService globalEloService;
    private KickerEloService seasonalEloService;
    private PlayerMatchFactsViewService playerMatchFactsViewService;
    private KickerAchievementEvaluationService achievementEvaluationService;
    private KickerWinChanceService winChanceService;
    private KickerEloRecalculationServiceDefault service;

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        globalEloService = mock(KickerEloService.class);
        seasonalEloService = mock(KickerEloService.class);
        playerMatchFactsViewService = mock(PlayerMatchFactsViewService.class);
        achievementEvaluationService = mock(KickerAchievementEvaluationService.class);
        winChanceService = mock(KickerWinChanceService.class);
        service = new KickerEloRecalculationServiceDefault(
                matchRepository,
                List.of(globalEloService, seasonalEloService),
                playerMatchFactsViewService,
                achievementEvaluationService,
                winChanceService
        );
    }

    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void should_read_matches_once_and_recalculate_each_variant_then_evaluate_achievements_then_refresh() {
        List<KickerMatches> matches = List.of(TestKickerMatches.singlesMatch(
                UUID.randomUUID(), TestPlayers.alice(UUID.randomUUID()), TestPlayers.bob(UUID.randomUUID()), 10, 5));
        when(matchRepository.getAllByOrderByCreatedAtAsc()).thenReturn(matches);

        service.recalculateElo();

        InOrder inOrder = inOrder(matchRepository, globalEloService, seasonalEloService, winChanceService,
                achievementEvaluationService, playerMatchFactsViewService);
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(matchRepository).getAllByOrderByCreatedAtAsc();
        inOrder.verify(globalEloService).recalculateAll(matches);
        inOrder.verify(seasonalEloService).recalculateAll(matches);
        inOrder.verify(winChanceService).recalculateAll();
        inOrder.verify(achievementEvaluationService).evaluateAllPlayers();
        inOrder.verify(playerMatchFactsViewService).refreshAfterCommit();
        verify(matchRepository, times(1)).getAllByOrderByCreatedAtAsc();
    }

    @Test
    void should_propagate_failure_when_evaluation_fails_during_recalculation() {
        doThrow(new IllegalStateException("evaluation failed")).when(achievementEvaluationService).evaluateAllPlayers();

        assertThatThrownBy(() -> service.recalculateElo())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("evaluation failed");
        verify(playerMatchFactsViewService, never()).refreshAfterCommit();
    }

    @Test
    void should_calculate_elo_in_order_and_evaluate_match_players_after_commit() {
        startTransaction();

        service.handleMatchCreated(doubles);

        InOrder inOrder = inOrder(globalEloService, seasonalEloService, winChanceService, playerMatchFactsViewService);
        inOrder.verify(globalEloService).calculateElo(doubles);
        inOrder.verify(seasonalEloService).calculateElo(doubles);
        inOrder.verify(winChanceService).calculateWinChance(doubles);
        inOrder.verify(playerMatchFactsViewService).refreshAfterCommit();
        verifyNoInteractions(achievementEvaluationService);

        TransactionSynchronizationUtils.triggerAfterCommit();

        verify(achievementEvaluationService).evaluatePlayers(Set.of(a.getId(), b.getId(), c.getId(), d.getId()));
    }

    @Test
    void should_lock_then_recalculate_only_win_chances() {
        service.recalculateWinChances();

        InOrder inOrder = inOrder(matchRepository, winChanceService);
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(winChanceService).recalculateAll();
        verify(matchRepository, never()).getAllByOrderByCreatedAtAsc();
        verifyNoInteractions(globalEloService, seasonalEloService, achievementEvaluationService,
                playerMatchFactsViewService);
    }

    @Test
    void should_propagate_failure_when_win_chance_calculation_fails_at_creation() {
        startTransaction();
        doThrow(new IllegalStateException("win chance failed")).when(winChanceService).calculateWinChance(doubles);

        assertThatThrownBy(() -> service.handleMatchCreated(doubles))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("win chance failed");
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        verify(playerMatchFactsViewService, never()).refreshAfterCommit();
    }

    @Test
    void should_evaluate_players_immediately_when_no_transaction_is_active() {
        KickerMatches singles = TestKickerMatches.singlesMatch(UUID.randomUUID(), a, b, 10, 4);

        service.handleMatchCreated(singles);

        verify(achievementEvaluationService).evaluatePlayers(Set.of(a.getId(), b.getId()));
    }

    @Test
    void should_evaluate_players_before_view_refresh_after_commit() {
        startTransaction();
        doAnswer(invocation -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    throw new IllegalStateException("view refresh failed");
                }
            });
            return null;
        }).when(playerMatchFactsViewService).refreshAfterCommit();
        service.handleMatchCreated(doubles);

        assertThatThrownBy(TransactionSynchronizationUtils::triggerAfterCommit)
                .hasMessage("view refresh failed");
        verify(achievementEvaluationService).evaluatePlayers(anyCollection());
    }

    @Test
    void should_log_and_swallow_failure_when_evaluation_after_match_fails(CapturedOutput output) {
        doThrow(new IllegalStateException("evaluation failed"))
                .when(achievementEvaluationService).evaluatePlayers(anyCollection());

        service.handleMatchCreated(doubles);

        verify(playerMatchFactsViewService).refreshAfterCommit();
        assertThat(output.getOut())
                .contains("Achievement evaluation failed after match " + doubles.getId())
                .contains("evaluation failed");
    }

    // Simulates the transaction opened by createMatch, without a transaction manager.
    private static void startTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }
}
