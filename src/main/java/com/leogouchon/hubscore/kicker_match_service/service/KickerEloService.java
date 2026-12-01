package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;

import java.sql.Timestamp;
import java.util.List;

public interface KickerEloService {
    void calculateElo(KickerMatches match);

    void recalculateAllElo();

    void recalculateFromDate(Timestamp cutoff);

    void recalculateAll(List<KickerMatches> matches);
}
