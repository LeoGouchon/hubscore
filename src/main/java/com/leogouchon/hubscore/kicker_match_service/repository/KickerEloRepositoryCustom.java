package com.leogouchon.hubscore.kicker_match_service.repository;

import java.util.List;

public interface KickerEloRepositoryCustom {
    void insertAll(List<KickerEloRow> rows);
}
