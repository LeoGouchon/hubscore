package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Finished seasons ended in 3rd place or better.
 */
@Component
@Order(70)
public class SeasonTopThreeAchievementRule extends SeasonPodiumAchievementRule {

    public SeasonTopThreeAchievementRule() {
        super("SEASON_TOP_THREE", 3, List.of(1, 3, 5, 10, 15));
    }
}
