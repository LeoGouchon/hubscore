package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;

import java.util.List;

public interface KickerMatchWinChanceRepositoryCustom {
    void insertAll(List<KickerMatchWinChances> rows);
}
