package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Finished seasons ended in 3rd place.
 */
@Component
@Order(70)
public class SeasonThirdAchievementRule extends SeasonPodiumAchievementRule {

    public SeasonThirdAchievementRule() {
        super("SEASON_THIRD", 3);
    }
}
