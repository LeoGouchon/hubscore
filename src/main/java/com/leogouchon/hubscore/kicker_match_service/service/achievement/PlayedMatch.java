package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.PlayerMatchHistoryProjection;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A match seen by one of its players: own and opponent scores, partner ({@code null} in singles), opponents and the
 * player's global ELO after the match.
 */
public record PlayedMatch(
        UUID matchId,
        Instant playedAt,
        int ownScore,
        int opponentScore,
        UUID partnerId,
        List<UUID> opponentIds,
        int globalEloAfter
) {

    public PlayedMatch {
        opponentIds = List.copyOf(opponentIds);
    }

    public static PlayedMatch from(PlayerMatchHistoryProjection row) {
        UUID playerId = row.getPlayerId();
        boolean teamA = playerId.equals(row.getPlayer1AId()) || playerId.equals(row.getPlayer2AId());
        UUID teammate1 = teamA ? row.getPlayer1AId() : row.getPlayer1BId();
        UUID teammate2 = teamA ? row.getPlayer2AId() : row.getPlayer2BId();
        UUID partnerId = playerId.equals(teammate1) ? teammate2 : teammate1;
        List<UUID> opponentIds = (teamA
                ? Stream.of(row.getPlayer1BId(), row.getPlayer2BId())
                : Stream.of(row.getPlayer1AId(), row.getPlayer2AId()))
                .filter(Objects::nonNull)
                .toList();
        return new PlayedMatch(
                row.getMatchId(),
                row.getPlayedAt(),
                teamA ? row.getScoreA() : row.getScoreB(),
                teamA ? row.getScoreB() : row.getScoreA(),
                partnerId,
                opponentIds,
                row.getGlobalEloAfter()
        );
    }

    public boolean won() {
        return ownScore > opponentScore;
    }
}
