package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Finished seasons ended in 1st place.
 */
@Component
@Order(50)
public class SeasonChampionAchievementRule extends SeasonPodiumAchievementRule {

    public SeasonChampionAchievementRule() {
        super("SEASON_CHAMPION", 1, List.of(1, 2, 3, 5, 8));
    }
}
