package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchWinChanceRepository;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceCalculatorService;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceMatch;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import com.leogouchon.hubscore.testutil.TestWinChanceScenario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.A;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.B;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.C;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.D;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.scenarioMatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KickerWinChanceServiceDefaultTests {
    private KickerMatchRepository matchRepository;
    private KickerMatchWinChanceRepository winChanceRepository;
    private WinChanceCalculatorService calculator;
    private KickerWinChanceServiceDefault service;

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        winChanceRepository = mock(KickerMatchWinChanceRepository.class);
        calculator = mock(WinChanceCalculatorService.class);
        service = new KickerWinChanceServiceDefault(matchRepository, winChanceRepository, calculator);
    }

    @Test
    void should_store_chance_of_created_match() {
        List<WinChanceMatch> history = givenHistory(1, 2, 3);
        WinChanceMatch third = history.get(2);
        when(calculator.winChanceTeamA(history, List.of(A, C), List.of(B, D), third.playedAt())).thenReturn(0.7);

        service.calculateWinChance(matchEntity(third.matchId()));

        assertThat(insertedRows()).extracting(KickerMatchWinChances::getMatchId, KickerMatchWinChances::getWinChanceTeamA)
                .containsExactly(tuple(third.matchId(), 0.7));
    }

    @Test
    void should_clamp_chance_between_one_and_ninety_nine_percent() {
        givenHistory(1, 2);
        when(calculator.winChanceTeamA(anyList(), anyList(), anyList(), any())).thenReturn(0.999, 0.001);

        service.recalculateAll();

        assertThat(insertedRows()).extracting(KickerMatchWinChances::getWinChanceTeamA).containsExactly(0.99, 0.01);
    }

    @Test
    void should_fail_when_created_match_is_not_in_history() {
        givenHistory(1, 2);
        KickerMatches missing = matchEntity(UUID.randomUUID());

        assertThatThrownBy(() -> service.calculateWinChance(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("match not found in win chance history");
        verify(winChanceRepository, never()).insertAll(anyList());
    }

    @Test
    void should_rewrite_all_chances_when_recalculating() {
        List<WinChanceMatch> history = givenHistory(1, 2, 3);
        when(calculator.winChanceTeamA(anyList(), anyList(), anyList(), any())).thenReturn(0.6);

        service.recalculateAll();

        InOrder inOrder = inOrder(winChanceRepository);
        inOrder.verify(winChanceRepository).deleteAllInBatch();
        inOrder.verify(winChanceRepository).insertAll(anyList());
        assertThat(insertedRows()).extracting(KickerMatchWinChances::getMatchId)
                .containsExactlyElementsOf(history.stream().map(WinChanceMatch::matchId).toList());
        history.forEach(match -> verify(calculator)
                .winChanceTeamA(history, match.teamA(), match.teamB(), match.playedAt()));
    }

    @Test
    void should_store_nothing_when_there_is_no_match() {
        givenHistory();

        service.recalculateAll();

        assertThat(insertedRows()).isEmpty();
    }

    private List<WinChanceMatch> givenHistory(int... numbers) {
        List<WinChanceMatch> history = IntStream.of(numbers)
                .mapToObj(number -> scenarioMatch(number).toWinChanceMatch())
                .toList();
        when(matchRepository.findAllForWinChance())
                .thenReturn(history.stream().map(TestWinChanceScenario::projection).toList());
        return history;
    }

    @SuppressWarnings("unchecked")
    private List<KickerMatchWinChances> insertedRows() {
        ArgumentCaptor<List<KickerMatchWinChances>> rows = ArgumentCaptor.forClass(List.class);
        verify(winChanceRepository).insertAll(rows.capture());
        return rows.getValue();
    }

    // Only its id is read: the teams and the date come from the history.
    private static KickerMatches matchEntity(UUID id) {
        return TestKickerMatches.match(id, TestPlayers.player(A), TestPlayers.player(C), TestPlayers.player(B),
                TestPlayers.player(D), 10, 6);
    }
}
