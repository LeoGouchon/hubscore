package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Matches played, singles and doubles.
 */
@Component
@Order(10)
public class MatchesPlayedAchievementRule implements AchievementRule {
    private static final List<Integer> THRESHOLDS = List.of(10, 50, 100, 250, 500, 1000, 1500, 2000, 5000);

    @Override
    public String code() {
        return "MATCHES_PLAYED";
    }

    @Override
    public List<Integer> thresholds() {
        return THRESHOLDS;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        List<AchievementStep> steps = new ArrayList<>();
        for (PlayedMatch match : history.matches()) {
            steps.add(new AchievementStep(match.playedAt(), steps.size() + 1));
        }
        return new AchievementProgress(steps.size(), steps);
    }
}
