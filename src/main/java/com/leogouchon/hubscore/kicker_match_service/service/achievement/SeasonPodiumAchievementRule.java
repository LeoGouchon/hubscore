package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finished seasons ended at a given place of the season ranking. Each podium is dated from the end of its season.
 */
public abstract class SeasonPodiumAchievementRule implements AchievementRule {
    private static final List<Integer> THRESHOLDS = List.of(1, 2, 3, 5, 8);

    private final String code;
    private final int place;

    protected SeasonPodiumAchievementRule(String code, int place) {
        this.code = code;
        this.place = place;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public List<Integer> thresholds() {
        return THRESHOLDS;
    }

    @Override
    public AchievementProgress measure(PlayerHistory history) {
        List<AchievementStep> steps = new ArrayList<>();
        history.podiumFinishes().stream()
                .filter(finish -> finish.place() == place)
                .sorted(Comparator.comparing(PodiumFinish::awardedAt))
                .forEach(finish -> steps.add(new AchievementStep(finish.awardedAt(), steps.size() + 1)));
        return new AchievementProgress(steps.size(), steps);
    }
}
