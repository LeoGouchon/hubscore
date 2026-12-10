package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Distinct partners met in doubles, won or lost, as in the partners of the player page. Singles add none.
 */
@Component
@Order(30)
public class DistinctPartnersAchievementRule implements AchievementRule {
    private static final List<Integer> THRESHOLDS = List.of(3, 5, 10, 15, 20, 30);

    @Override
    public String code() {
        return "DISTINCT_PARTNERS";
    }

    @Override
    public List<Integer> thresholds() {
        return THRESHOLDS;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        Set<UUID> partners = new HashSet<>();
        List<AchievementStep> steps = new ArrayList<>();
        for (PlayedMatch match : history.matches()) {
            if (match.partnerId() != null && partners.add(match.partnerId())) {
                steps.add(new AchievementStep(match.playedAt(), partners.size()));
            }
        }
        return new AchievementProgress(partners.size(), steps);
    }
}
