package com.leogouchon.hubscore.testutil;

import com.leogouchon.hubscore.kicker_match_service.repository.projection.WinChanceMatchProjection;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceMatch;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Frozen scenario of specs/win-chance-goal-difference/analysis/reference.py, with its raw win chances. All dates are in
 * one Paris summer-time period, so that the gaps between matches do not depend on the time zone of the database.
 */
public final class TestWinChanceScenario {
    public static final UUID A = player('a');
    public static final UUID B = player('b');
    public static final UUID C = player('c');
    public static final UUID D = player('d');
    public static final UUID E = player('e');
    public static final UUID F = player('f');

    public static final List<ScenarioMatch> MATCHES = List.of(
            match(1, "2026-04-01T12:00", List.of(A), List.of(B), 10, 4, 0.5),
            match(2, "2026-04-01T12:00", List.of(C), List.of(D), 10, 8, 0.5),
            match(3, "2026-04-03T18:00", List.of(A, C), List.of(B, D), 10, 6, 0.7628650818),
            match(4, "2026-04-08T12:30", List.of(A), List.of(C), 7, 10, 0.5795609575),
            match(5, "2026-04-15T12:00", List.of(B, C), List.of(A, D), 10, -3, 0.3998688345),
            match(6, "2026-04-22T09:15", List.of(E), List.of(A), 10, 9, 0.4878900241),
            match(7, "2026-05-06T12:00", List.of(A, B), List.of(C, E), 10, 5, 0.3348390318),
            match(8, "2026-05-06T12:00", List.of(D), List.of(B), 10, 7, 0.3366349980),
            match(9, "2026-10-15T12:00", List.of(A), List.of(B), 10, 2, 0.5409138091),
            match(10, "2026-10-16T12:00", List.of(F, A), List.of(D, C), 4, 10, 0.5462437615)
    );

    private TestWinChanceScenario() {
    }

    /**
     * Match {@code S<number>} of the scenario, from 1 to 10.
     */
    public static ScenarioMatch scenarioMatch(int number) {
        return MATCHES.get(number - 1);
    }

    public static List<WinChanceMatch> history() {
        return MATCHES.stream().map(ScenarioMatch::toWinChanceMatch).toList();
    }

    public static WinChanceMatchProjection projection(WinChanceMatch match) {
        return new WinChanceMatchProjection() {
            @Override
            public UUID getMatchId() {
                return match.matchId();
            }

            @Override
            public Instant getPlayedAt() {
                return match.playedAt();
            }

            @Override
            public Integer getScoreA() {
                return match.scoreA();
            }

            @Override
            public Integer getScoreB() {
                return match.scoreB();
            }

            @Override
            public UUID getPlayer1AId() {
                return match.teamA().getFirst();
            }

            @Override
            public UUID getPlayer2AId() {
                return match.teamA().size() > 1 ? match.teamA().get(1) : null;
            }

            @Override
            public UUID getPlayer1BId() {
                return match.teamB().getFirst();
            }

            @Override
            public UUID getPlayer2BId() {
                return match.teamB().size() > 1 ? match.teamB().get(1) : null;
            }
        };
    }

    private static UUID player(char letter) {
        return UUID.fromString("00000000-0000-0000-0000-00000000000" + letter);
    }

    private static ScenarioMatch match(int number, String playedAt, List<UUID> teamA, List<UUID> teamB, int scoreA,
                                       int scoreB, double expectedWinChanceTeamA) {
        UUID id = UUID.fromString("00000000-0000-0000-0002-0000000000%02d".formatted(number));
        return new ScenarioMatch(id, LocalDateTime.parse(playedAt), teamA, teamB, scoreA, scoreB,
                expectedWinChanceTeamA);
    }

    public record ScenarioMatch(
            UUID id,
            LocalDateTime playedAt,
            List<UUID> teamA,
            List<UUID> teamB,
            int scoreA,
            int scoreB,
            double expectedWinChanceTeamA
    ) {
        public WinChanceMatch toWinChanceMatch() {
            return new WinChanceMatch(id, playedAt.toInstant(ZoneOffset.UTC), teamA, teamB, scoreA, scoreB);
        }
    }
}
