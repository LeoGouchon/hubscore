package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.WinChanceMatchProjection;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A match as seen by the win chance calculation: date, players of each team (one or two) and scores.
 */
public record WinChanceMatch(
        UUID matchId,
        Instant playedAt,
        List<UUID> teamA,
        List<UUID> teamB,
        int scoreA,
        int scoreB
) {

    public WinChanceMatch {
        teamA = List.copyOf(teamA);
        teamB = List.copyOf(teamB);
    }

    public static WinChanceMatch from(WinChanceMatchProjection row) {
        return new WinChanceMatch(
                row.getMatchId(),
                row.getPlayedAt(),
                team(row.getPlayer1AId(), row.getPlayer2AId()),
                team(row.getPlayer1BId(), row.getPlayer2BId()),
                row.getScoreA(),
                row.getScoreB()
        );
    }

    private static List<UUID> team(UUID player1, UUID player2) {
        return Stream.of(player1, player2).filter(Objects::nonNull).toList();
    }
}
