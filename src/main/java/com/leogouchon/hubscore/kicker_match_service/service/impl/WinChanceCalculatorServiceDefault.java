package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.service.WinChanceCalculatorService;
import com.leogouchon.hubscore.kicker_match_service.service.WinChanceMatch;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Each player has a strength, the goal difference they bring to their team against an average player. Strengths are
 * fitted together by a Bayesian ridge regression on the goal differences of earlier matches, older matches weighing
 * less (exponential decay); the win chance is the probability that the expected goal difference is positive, given
 * the uncertainty on the strengths.
 */
@Service
public class WinChanceCalculatorServiceDefault implements WinChanceCalculatorService {
    // Tuned by specs/win-chance-goal-difference/analysis/tune.py (best mean log-loss over the whole history).
    private static final double HALF_LIFE_DAYS = 90;
    private static final double STRENGTH_PRIOR_SD = 7;
    private static final double GOAL_DIFFERENCE_NOISE_SD = 4;
    // Valid scores go from 10 to -10: the cap only guards against a typo.
    private static final long MAX_GOAL_DIFFERENCE = 20;
    private static final double MILLIS_PER_DAY = 86_400_000.0;
    private static final double LOG_SQRT_TWO_PI = 0.91893853320467274178;

    // shortcut: O(n²) over a full recalculation, fine for ~10k matches; switch to an incremental update beyond
    @Override
    public double winChanceTeamA(List<WinChanceMatch> history, List<UUID> teamA, List<UUID> teamB, Instant at) {
        List<WinChanceMatch> earlier = history.stream().filter(match -> match.playedAt().isBefore(at)).toList();
        Map<UUID, Integer> index = new HashMap<>();
        earlier.forEach(match -> addPlayers(index, match.teamA(), match.teamB()));
        addPlayers(index, teamA, teamB);

        int size = index.size();
        double noiseVariance = GOAL_DIFFERENCE_NOISE_SD * GOAL_DIFFERENCE_NOISE_SD;
        double[][] precision = new double[size][size];
        double[] weightedDifferences = new double[size];
        for (WinChanceMatch match : earlier) {
            double days = (at.toEpochMilli() - match.playedAt().toEpochMilli()) / MILLIS_PER_DAY;
            double weight = Math.pow(0.5, days / HALF_LIFE_DAYS) / noiseVariance;
            double goalDifference = Math.clamp((long) match.scoreA() - match.scoreB(), -MAX_GOAL_DIFFERENCE,
                    MAX_GOAL_DIFFERENCE);
            List<Term> terms = terms(index, match.teamA(), match.teamB());
            for (Term row : terms) {
                weightedDifferences[row.player()] += weight * goalDifference * row.coefficient();
                for (Term column : terms) {
                    precision[row.player()][column.player()] += weight * row.coefficient() * column.coefficient();
                }
            }
        }
        for (int i = 0; i < size; i++) {
            precision[i][i] += 1 / (STRENGTH_PRIOR_SD * STRENGTH_PRIOR_SD);
        }

        double[] match = new double[size];
        terms(index, teamA, teamB).forEach(term -> match[term.player()] += term.coefficient());
        double[][] cholesky = cholesky(precision);
        double expectedDifference = dot(match, solve(cholesky, weightedDifferences));
        double variance = noiseVariance + dot(match, solve(cholesky, match));
        return normalCdf(expectedDifference / Math.sqrt(variance));
    }

    /**
     * Standard normal cumulative distribution, by Marsaglia's Taylor series (absolute error around 1e-15).
     */
    static double normalCdf(double x) {
        // Also catches NaN, which would never end the series.
        if (!(Math.abs(x) <= 8)) {
            return x > 0 ? 1 : 0;
        }
        double sum = x;
        double previous = 0;
        double term = x;
        double square = x * x;
        for (int i = 1; sum != previous; ) {
            previous = sum;
            i += 2;
            term *= square / i;
            sum = previous + term;
        }
        return 0.5 + sum * Math.exp(-square / 2 - LOG_SQRT_TWO_PI);
    }

    private static void addPlayers(Map<UUID, Integer> index, List<UUID> teamA, List<UUID> teamB) {
        teamA.forEach(player -> index.putIfAbsent(player, index.size()));
        teamB.forEach(player -> index.putIfAbsent(player, index.size()));
    }

    // A team weighs 1 in total: +1/|A| for each player of team A, -1/|B| for each player of team B.
    private static List<Term> terms(Map<UUID, Integer> index, List<UUID> teamA, List<UUID> teamB) {
        List<Term> terms = new ArrayList<>(teamA.size() + teamB.size());
        teamA.forEach(player -> terms.add(new Term(index.get(player), 1.0 / teamA.size())));
        teamB.forEach(player -> terms.add(new Term(index.get(player), -1.0 / teamB.size())));
        return terms;
    }

    private static double[][] cholesky(double[][] matrix) {
        int size = matrix.length;
        double[][] lower = new double[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j <= i; j++) {
                double sum = matrix[i][j];
                for (int k = 0; k < j; k++) {
                    sum -= lower[i][k] * lower[j][k];
                }
                lower[i][j] = i == j ? Math.sqrt(sum) : sum / lower[j][j];
            }
        }
        return lower;
    }

    // Solves (L Lᵀ) x = b by forward then backward substitution.
    private static double[] solve(double[][] lower, double[] b) {
        int size = b.length;
        double[] y = new double[size];
        for (int i = 0; i < size; i++) {
            double sum = b[i];
            for (int k = 0; k < i; k++) {
                sum -= lower[i][k] * y[k];
            }
            y[i] = sum / lower[i][i];
        }
        double[] x = new double[size];
        for (int i = size - 1; i >= 0; i--) {
            double sum = y[i];
            for (int k = i + 1; k < size; k++) {
                sum -= lower[k][i] * x[k];
            }
            x[i] = sum / lower[i][i];
        }
        return x;
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private record Term(int player, double coefficient) {
    }
}
