package com.leogouchon.hubscore.kicker_match_service.repository;

import java.util.List;

public interface KickerEloSeasonalRepositoryCustom {
    void insertAll(List<KickerEloSeasonalRow> rows);
}
