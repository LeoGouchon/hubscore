package com.leogouchon.hubscore.kicker_match_service.repository.projection;

import java.time.Instant;
import java.util.UUID;

/**
 * One match of a player, with both teams, the scores and the player's global ELO after the match.
 */
public interface PlayerMatchHistoryProjection {
    UUID getPlayerId();

    UUID getMatchId();

    Instant getPlayedAt();

    Integer getScoreA();

    Integer getScoreB();

    UUID getPlayer1AId();

    UUID getPlayer2AId();

    UUID getPlayer1BId();

    UUID getPlayer2BId();

    Integer getGlobalEloAfter();
}
