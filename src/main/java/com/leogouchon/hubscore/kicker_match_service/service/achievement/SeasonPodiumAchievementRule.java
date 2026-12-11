package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finished seasons ended at {@code maxPlace} or better in the season ranking. Each one is dated from the end of its
 * season.
 */
public abstract class SeasonPodiumAchievementRule implements AchievementRule {
    private final String code;
    private final int maxPlace;
    private final List<Integer> thresholds;

    protected SeasonPodiumAchievementRule(String code, int maxPlace, List<Integer> thresholds) {
        this.code = code;
        this.maxPlace = maxPlace;
        this.thresholds = thresholds;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public List<Integer> thresholds() {
        return thresholds;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        List<AchievementStep> steps = new ArrayList<>();
        history.podiumFinishes().stream()
                .filter(finish -> finish.place() <= maxPlace)
                .sorted(Comparator.comparing(PodiumFinish::awardedAt))
                .forEach(finish -> steps.add(new AchievementStep(finish.awardedAt(), steps.size() + 1)));
        return new AchievementProgress(steps.size(), steps);
    }
}
