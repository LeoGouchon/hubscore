package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchWinChanceRepository;
import com.leogouchon.hubscore.kicker_match_service.service.KickerWinChanceService;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceCalculatorService;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceMatch;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class KickerWinChanceServiceDefault implements KickerWinChanceService {
    private static final double MIN_WIN_CHANCE = 0.01;
    private static final double MAX_WIN_CHANCE = 0.99;

    private final KickerMatchRepository matchRepository;
    private final KickerMatchWinChanceRepository winChanceRepository;
    private final WinChanceCalculatorService calculator;

    public KickerWinChanceServiceDefault(KickerMatchRepository matchRepository,
                                         KickerMatchWinChanceRepository winChanceRepository,
                                         WinChanceCalculatorService calculator) {
        this.matchRepository = matchRepository;
        this.winChanceRepository = winChanceRepository;
        this.calculator = calculator;
    }

    @Override
    @Transactional
    public void calculateWinChance(KickerMatches match) {
        List<WinChanceMatch> history = readHistory();
        // The date read back, not the one in memory: creation and recalculation start from the same value.
        WinChanceMatch created = history.stream()
                .filter(row -> row.matchId().equals(match.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("match not found in win chance history: " + match.getId()));
        winChanceRepository.insertAll(List.of(winChance(history, created)));
    }

    @Override
    @Transactional
    public void recalculateAll() {
        List<WinChanceMatch> history = readHistory();
        winChanceRepository.deleteAllInBatch();
        winChanceRepository.insertAll(history.stream().map(match -> winChance(history, match)).toList());
    }

    private List<WinChanceMatch> readHistory() {
        return matchRepository.findAllForWinChance().stream().map(WinChanceMatch::from).toList();
    }

    private KickerMatchWinChances winChance(List<WinChanceMatch> history, WinChanceMatch match) {
        double chance = calculator.winChanceTeamA(history, match.teamA(), match.teamB(), match.playedAt());
        return new KickerMatchWinChances(match.matchId(), Math.clamp(chance, MIN_WIN_CHANCE, MAX_WIN_CHANCE));
    }
}
