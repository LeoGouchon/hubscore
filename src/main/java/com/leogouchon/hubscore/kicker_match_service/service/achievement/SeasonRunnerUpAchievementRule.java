package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Finished seasons ended in 2nd place.
 */
@Component
@Order(60)
public class SeasonRunnerUpAchievementRule extends SeasonPodiumAchievementRule {

    public SeasonRunnerUpAchievementRule() {
        super("SEASON_RUNNER_UP", 2);
    }
}
