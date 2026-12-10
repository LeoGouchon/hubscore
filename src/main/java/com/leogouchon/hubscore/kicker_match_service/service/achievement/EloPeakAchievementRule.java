package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.leogouchon.hubscore.kicker_match_service.service.KickerEloVisibilityRules.MIN_RANKED_MATCHES;

/**
 * Highest global ELO after a match, counted from the player's 10th match: the ELO of the first matches is not
 * significant yet. The value never goes down.
 */
@Component
@Order(40)
public class EloPeakAchievementRule implements AchievementRule {
    private static final List<Integer> THRESHOLDS =
            List.of(1550, 1600, 1700, 1800, 1900, 2000, 2100, 2200, 2300, 2400, 2500);

    @Override
    public String code() {
        return "ELO_PEAK";
    }

    @Override
    public List<Integer> thresholds() {
        return THRESHOLDS;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        List<PlayedMatch> matches = history.matches();
        if (matches.size() < MIN_RANKED_MATCHES) {
            return new AchievementProgress(null, List.of());
        }
        List<AchievementStep> steps = new ArrayList<>();
        int peak = Integer.MIN_VALUE;
        for (PlayedMatch match : matches.subList(MIN_RANKED_MATCHES - 1, matches.size())) {
            if (match.globalEloAfter() > peak) {
                peak = match.globalEloAfter();
                steps.add(new AchievementStep(match.playedAt(), peak));
            }
        }
        return new AchievementProgress(peak, steps);
    }
}
