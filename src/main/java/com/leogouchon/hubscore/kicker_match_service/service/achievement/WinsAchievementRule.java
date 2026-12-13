package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Matches won, singles and doubles.
 */
@Component
@Order(20)
public class WinsAchievementRule implements AchievementRule {
    private static final List<Integer> THRESHOLDS = List.of(10, 25, 50, 100, 250, 500, 1000);

    @Override
    public String code() {
        return "WINS";
    }

    @Override
    public List<Integer> thresholds() {
        return THRESHOLDS;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        List<AchievementStep> steps = new ArrayList<>();
        for (PlayedMatch match : history.matches()) {
            if (match.won()) {
                steps.add(new AchievementStep(match.playedAt(), steps.size() + 1));
            }
        }
        return new AchievementProgress(steps.size(), steps);
    }
}
