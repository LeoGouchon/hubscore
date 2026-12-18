package com.leogouchon.hubscore.kicker_match_service.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WinChanceCalculatorService {
    /**
     * Raw chance, strictly between 0 and 1, that {@code teamA} beats {@code teamB} in a match played at {@code at},
     * estimated from the goal differences of the {@code history} matches played strictly before {@code at}.
     */
    double winChanceTeamA(List<WinChanceMatch> history, List<UUID> teamA, List<UUID> teamB, Instant at);
}
