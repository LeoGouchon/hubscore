package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.service.WinChanceMatch;
import com.leogouchon.hubscore.testutil.TestWinChanceScenario.ScenarioMatch;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.A;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.B;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.C;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.D;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.MATCHES;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.history;
import static com.leogouchon.hubscore.testutil.TestWinChanceScenario.scenarioMatch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class WinChanceCalculatorServiceDefaultTests {
    private static final Instant PLAYED_AT = Instant.parse("2026-04-01T12:00:00Z");

    private final WinChanceCalculatorServiceDefault calculator = new WinChanceCalculatorServiceDefault();

    @Test
    void should_match_reference_script_on_frozen_scenario() {
        List<WinChanceMatch> history = history();

        for (ScenarioMatch match : MATCHES) {
            assertThat(chanceOf(history, match.toWinChanceMatch()))
                    .as(match.id().toString())
                    .isCloseTo(match.expectedWinChanceTeamA(), within(1e-6));
        }
    }

    @Test
    void should_return_half_when_history_is_empty() {
        assertThat(calculator.winChanceTeamA(List.of(), List.of(A), List.of(B), PLAYED_AT)).isEqualTo(0.5);
    }

    @Test
    void should_return_half_when_all_players_are_new() {
        double chance = calculator.winChanceTeamA(history(), List.of(UUID.randomUUID()), List.of(UUID.randomUUID()),
                Instant.parse("2026-11-01T12:00:00Z"));

        assertThat(chance).isEqualTo(0.5);
    }

    @Test
    void should_ignore_matches_played_at_same_instant_or_later() {
        WinChanceMatch first = scenarioMatch(1).toWinChanceMatch();
        WinChanceMatch third = scenarioMatch(3).toWinChanceMatch();
        List<WinChanceMatch> firstTwo = List.of(first, scenarioMatch(2).toWinChanceMatch());

        assertThat(calculator.winChanceTeamA(List.of(first), first.teamA(), first.teamB(), first.playedAt()))
                .isEqualTo(0.5);
        assertThat(chanceOf(history(), third)).isEqualTo(chanceOf(firstTwo, third));
    }

    @Test
    void should_swap_chances_when_teams_are_swapped() {
        List<WinChanceMatch> history = history();

        for (ScenarioMatch match : MATCHES) {
            double chanceA = calculator.winChanceTeamA(history, match.teamA(), match.teamB(),
                    match.toWinChanceMatch().playedAt());
            double chanceB = calculator.winChanceTeamA(history, match.teamB(), match.teamA(),
                    match.toWinChanceMatch().playedAt());

            assertThat(chanceA + chanceB).isCloseTo(1, within(1e-12));
        }
    }

    @Test
    void should_stay_finite_and_strictly_between_zero_and_one() {
        List<WinChanceMatch> history = history();

        for (ScenarioMatch match : MATCHES) {
            assertThat(chanceOf(history, match.toWinChanceMatch())).isFinite().isStrictlyBetween(0.0, 1.0);
        }
    }

    @Test
    void should_cap_goal_difference_at_twenty() {
        double capped = chanceAfterOnePastMatch(10, -10);

        assertThat(chanceAfterOnePastMatch(10, -1000)).isEqualTo(capped);
        assertThat(chanceAfterOnePastMatch(Integer.MAX_VALUE, Integer.MIN_VALUE)).isEqualTo(capped);
    }

    @Test
    void should_weigh_each_player_of_a_pair_by_half() {
        List<WinChanceMatch> history = List.of(pastMatch(10, 0));
        Instant nextDay = PLAYED_AT.plus(1, ChronoUnit.DAYS);

        double singles = calculator.winChanceTeamA(history, List.of(A), List.of(B), nextDay);
        double doubles = calculator.winChanceTeamA(history, List.of(A, C), List.of(B, D), nextDay);

        assertThat(singles).isGreaterThan(doubles);
        assertThat(doubles).isGreaterThan(0.5);
        // A pair made of the same player twice weighs that player alone only with a weight of 1/2 each.
        assertThat(calculator.winChanceTeamA(history, List.of(A, A), List.of(B, B), nextDay))
                .isCloseTo(singles, within(1e-12));
    }

    @Test
    void should_drift_back_to_half_after_a_long_break() {
        List<WinChanceMatch> history = List.of(pastMatch(10, 2));

        double oneDay = chanceAfter(history, 1);
        double oneYear = chanceAfter(history, 365);
        double tenYears = chanceAfter(history, 3650);

        assertThat(oneDay).isGreaterThan(oneYear);
        assertThat(oneYear).isGreaterThan(tenYears);
        assertThat(tenYears).isGreaterThan(0.5);
        assertThat(tenYears - 0.5).isLessThan(0.01);
    }

    @Test
    void should_approximate_normal_cdf_within_1e_7() {
        double[][] expected = {
                {0, 0.5},
                {0.5, 0.6914624612740131},
                {1, 0.8413447460685429},
                {1.96, 0.9750021048517795},
                {3, 0.9986501019683699},
                {6, 0.9999999990134124}
        };

        for (double[] point : expected) {
            assertThat(WinChanceCalculatorServiceDefault.normalCdf(point[0])).isCloseTo(point[1], within(1e-7));
            assertThat(WinChanceCalculatorServiceDefault.normalCdf(-point[0])).isCloseTo(1 - point[1], within(1e-7));
        }
    }

    private double chanceOf(List<WinChanceMatch> history, WinChanceMatch match) {
        return calculator.winChanceTeamA(history, match.teamA(), match.teamB(), match.playedAt());
    }

    private double chanceAfterOnePastMatch(int scoreA, int scoreB) {
        return chanceAfter(List.of(pastMatch(scoreA, scoreB)), 1);
    }

    private double chanceAfter(List<WinChanceMatch> history, int days) {
        return calculator.winChanceTeamA(history, List.of(A), List.of(B), PLAYED_AT.plus(days, ChronoUnit.DAYS));
    }

    private static WinChanceMatch pastMatch(int scoreA, int scoreB) {
        return new WinChanceMatch(UUID.randomUUID(), PLAYED_AT, List.of(A), List.of(B), scoreA, scoreB);
    }
}
