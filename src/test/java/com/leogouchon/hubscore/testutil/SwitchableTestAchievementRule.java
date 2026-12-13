package com.leogouchon.hubscore.testutil;

import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementProgress;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementStep;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayedMatch;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayerHistory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.util.ArrayList;
import java.util.List;

/**
 * Achievement that exists only in the tests (declared as a bean by the test): proves that adding a rule needs no
 * migration, and makes the evaluation fail on demand.
 */
@Order(Ordered.LOWEST_PRECEDENCE)
public class SwitchableTestAchievementRule implements AchievementRule {
    public static final String CODE = "TEST_ACHIEVEMENT";

    private volatile boolean failing;

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public List<Integer> thresholds() {
        return List.of(1, 2);
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        if (failing) {
            throw new IllegalStateException("Test achievement evaluation failed");
        }
        List<AchievementStep> steps = new ArrayList<>();
        for (PlayedMatch match : history.matches()) {
            steps.add(new AchievementStep(match.playedAt(), steps.size() + 1));
        }
        return new AchievementProgress(steps.size(), steps);
    }
}
