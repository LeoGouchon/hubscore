package com.leogouchon.hubscore.kicker_match_service.service;

import java.util.Collection;
import java.util.UUID;

/**
 * Evaluates achievements: measures every rule of the catalogue on the whole history of a player, then aligns the stored
 * value and levels (adds, removes or redates levels). Every method waits for a running history correction.
 */
public interface KickerAchievementEvaluationService {

    /**
     * Evaluates the given players. Called by the ELO facade after the commit of a match creation, in a new transaction:
     * a failure never undoes the match.
     */
    void evaluatePlayers(Collection<UUID> playerIds);

    /**
     * Evaluates every player who has a match or a stored achievement, and deletes the achievements no longer in the
     * catalogue. Called by the ELO facade inside the transaction of a history correction (match deletion, ELO
     * recalculation), so that a failure undoes the correction; also called at startup to catch up.
     */
    void evaluateAllPlayers();

    /**
     * Evaluates the podium players of the last finished season, the only ones who can earn a podium achievement when a
     * season ends. Called every hour, in its own transaction.
     */
    void evaluateLastFinishedSeasonPodium();
}
