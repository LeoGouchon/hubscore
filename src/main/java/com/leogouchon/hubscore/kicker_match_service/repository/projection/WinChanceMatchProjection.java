package com.leogouchon.hubscore.kicker_match_service.repository.projection;

import java.time.Instant;
import java.util.UUID;

/**
 * One match as read by the win chance calculation: date, scores and players (second players null in a singles match).
 */
public interface WinChanceMatchProjection {
    UUID getMatchId();

    Instant getPlayedAt();

    Integer getScoreA();

    Integer getScoreB();

    UUID getPlayer1AId();

    UUID getPlayer2AId();

    UUID getPlayer1BId();

    UUID getPlayer2BId();
}
