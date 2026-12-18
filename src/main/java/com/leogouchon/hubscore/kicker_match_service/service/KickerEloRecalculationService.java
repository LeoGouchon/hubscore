package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;

/**
 * Single entry point of every match write: keeps the data derived from the matches up to date (global ELO, seasonal
 * ELO, win chances, achievements, mv_player_match_facts).
 */
public interface KickerEloRecalculationService {

    /**
     * Recalculates the whole history in the current transaction (match deletion, ELO recalculation): both ELOs, the
     * win chances, then the achievements of every player, then the view after the commit. A failure undoes everything.
     */
    void recalculateElo();

    /**
     * Calculates both ELOs and the win chance of a match just saved, then, after the commit, evaluates the achievements
     * of its players and refreshes the view. A failure of the evaluation is logged and never undoes the match.
     */
    void handleMatchCreated(KickerMatches match);

    /**
     * Locks the match writes and recalculates the win chances of every match, without the ELO, in the current
     * transaction (startup).
     */
    void recalculateWinChances();
}
