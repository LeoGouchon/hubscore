package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;

/**
 * Stores the win chance of each match, calculated from the matches played strictly before it and kept between 1 % and
 * 99 %. Called only by {@link KickerEloRecalculationService}, in its transaction.
 */
public interface KickerWinChanceService {

    /**
     * Calculates and stores the win chance of a match already saved in the current transaction.
     */
    void calculateWinChance(KickerMatches match);

    /**
     * Replaces the stored win chances of every match.
     */
    void recalculateAll();
}
