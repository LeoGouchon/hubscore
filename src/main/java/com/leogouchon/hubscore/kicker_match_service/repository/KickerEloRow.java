package com.leogouchon.hubscore.kicker_match_service.repository;

import java.util.UUID;

public record KickerEloRow(UUID matchId, UUID playerId, int eloBeforeMatch, int eloAfterMatch) {
}
