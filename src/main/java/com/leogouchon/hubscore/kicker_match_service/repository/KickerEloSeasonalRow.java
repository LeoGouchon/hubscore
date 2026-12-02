package com.leogouchon.hubscore.kicker_match_service.repository;

import java.util.UUID;

public record KickerEloSeasonalRow(UUID matchId, UUID playerId, int eloBeforeMatch, int eloAfterMatch,
                                   int seasonYear, int seasonQuarter) {
}
