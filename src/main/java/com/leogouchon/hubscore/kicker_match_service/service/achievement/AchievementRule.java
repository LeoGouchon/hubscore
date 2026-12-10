package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.util.List;

/**
 * One achievement of the catalogue. A rule is a stateless {@code @Component} with an {@code @Order} that sets its place
 * in the catalogue; {@link AchievementCatalog} collects them all.
 */
public interface AchievementRule {

    /**
     * @return the stable code of the achievement, sent to the front
     */
    String code();

    /**
     * @return the threshold of each level, strictly increasing: level n is unlocked at {@code thresholds().get(n - 1)}
     */
    List<Integer> thresholds();

    /**
     * Measures the achievement on the whole history of a player.
     *
     * @return the current value and the dated steps of the value, in chronological order
     */
    AchievementProgress measure(PlayerHistory history);
}
