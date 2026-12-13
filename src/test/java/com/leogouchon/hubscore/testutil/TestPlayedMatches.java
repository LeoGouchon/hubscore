package com.leogouchon.hubscore.testutil;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.PlayerMatchHistoryProjection;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayedMatch;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Match histories for the achievement rules: one match a day from {@code 2026-01-01T12:00:00Z}.
 */
public final class TestPlayedMatches {
    private static final Instant FIRST_DAY = Instant.parse("2026-01-01T12:00:00Z");

    private TestPlayedMatches() {
    }

    public static Instant at(int day) {
        return FIRST_DAY.plus(day, ChronoUnit.DAYS);
    }

    /**
     * A 10-5 win or a 5-10 loss on {@code day}: doubles with {@code partnerId}, singles when it is {@code null}.
     */
    public static PlayedMatch playedMatch(int day, boolean won, UUID partnerId, int globalEloAfter) {
        List<UUID> opponents = partnerId == null
                ? List.of(UUID.randomUUID())
                : List.of(UUID.randomUUID(), UUID.randomUUID());
        return new PlayedMatch(UUID.randomUUID(), at(day), won ? 10 : 5, won ? 5 : 10, partnerId, opponents,
                globalEloAfter);
    }

    public static PlayerMatchHistoryProjection historyRow(
            UUID playerId,
            UUID matchId,
            Instant playedAt,
            UUID player1A,
            UUID player2A,
            UUID player1B,
            UUID player2B,
            int scoreA,
            int scoreB,
            int globalEloAfter
    ) {
        return new PlayerMatchHistoryProjection() {
            @Override
            public UUID getPlayerId() {
                return playerId;
            }

            @Override
            public UUID getMatchId() {
                return matchId;
            }

            @Override
            public Instant getPlayedAt() {
                return playedAt;
            }

            @Override
            public Integer getScoreA() {
                return scoreA;
            }

            @Override
            public Integer getScoreB() {
                return scoreB;
            }

            @Override
            public UUID getPlayer1AId() {
                return player1A;
            }

            @Override
            public UUID getPlayer2AId() {
                return player2A;
            }

            @Override
            public UUID getPlayer1BId() {
                return player1B;
            }

            @Override
            public UUID getPlayer2BId() {
                return player2B;
            }

            @Override
            public Integer getGlobalEloAfter() {
                return globalEloAfter;
            }
        };
    }
}
