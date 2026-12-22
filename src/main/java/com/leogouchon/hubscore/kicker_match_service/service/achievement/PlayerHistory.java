package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.util.List;
import java.util.UUID;

/**
 * Everything a rule can measure for a player: matches in chronological order and podiums of finished seasons.
 */
public record PlayerHistory(UUID playerId, List<PlayedMatch> matches, List<PodiumFinish> podiumFinishes) {

    public PlayerHistory {
        matches = List.copyOf(matches);
        podiumFinishes = List.copyOf(podiumFinishes);
    }

    public static PlayerHistory empty(UUID playerId) {
        return new PlayerHistory(playerId, List.of(), List.of());
    }
}
