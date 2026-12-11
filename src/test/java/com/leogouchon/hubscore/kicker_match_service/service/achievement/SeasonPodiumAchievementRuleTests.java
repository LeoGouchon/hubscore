package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import com.leogouchon.hubscore.kicker_match_service.service.KickerSeason;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SeasonPodiumAchievementRuleTests {
    private static final UUID PLAYER = UUID.randomUUID();
    private static final KickerSeason FIRST_SEASON = new KickerSeason(2024, 1);

    private final SeasonChampionAchievementRule champion = new SeasonChampionAchievementRule();
    private final SeasonTopTwoAchievementRule topTwo = new SeasonTopTwoAchievementRule();
    private final SeasonTopThreeAchievementRule topThree = new SeasonTopThreeAchievementRule();

    @Test
    void should_date_each_level_from_end_of_season_when_champion_twice() {
        List<PodiumFinish> finishes = List.of(finish(FIRST_SEASON, 1), finish(FIRST_SEASON.next().next(), 1));

        AchievementProgress progress = champion.measure(history(finishes));

        assertThat(progress.currentValue()).isEqualTo(2);
        assertThat(progress.unlockedLevels(champion.thresholds())).isEqualTo(Map.of(
                1, FIRST_SEASON.end(),
                2, FIRST_SEASON.next().next().end()
        ));
    }

    @Test
    void should_count_fourth_title_without_new_level() {
        AchievementProgress progress = champion.measure(history(championOf(4)));

        assertThat(progress.currentValue()).isEqualTo(4);
        assertThat(progress.unlockedLevels(champion.thresholds())).containsOnlyKeys(1, 2, 3);
    }

    @Test
    void should_date_every_level_when_champion_nine_times() {
        List<PodiumFinish> finishes = championOf(9);

        AchievementProgress progress = champion.measure(history(finishes));

        assertThat(progress.currentValue()).isEqualTo(9);
        assertThat(progress.unlockedLevels(champion.thresholds())).isEqualTo(Map.of(
                1, finishes.get(0).awardedAt(),
                2, finishes.get(1).awardedAt(),
                3, finishes.get(2).awardedAt(),
                4, finishes.get(4).awardedAt(),
                5, finishes.get(7).awardedAt()
        ));
    }

    @Test
    void should_count_first_place_for_every_season_achievement() {
        PlayerHistory history = history(List.of(finish(FIRST_SEASON, 1)));

        for (SeasonPodiumAchievementRule rule : List.of(champion, topTwo, topThree)) {
            AchievementProgress progress = rule.measure(history);
            assertThat(progress.currentValue()).as(rule.code()).isEqualTo(1);
            assertThat(progress.unlockedLevels(rule.thresholds())).as(rule.code())
                    .isEqualTo(Map.of(1, FIRST_SEASON.end()));
        }
    }

    @Test
    void should_count_second_place_for_top_two_and_top_three() {
        PlayerHistory history = history(List.of(finish(FIRST_SEASON, 2)));

        assertThat(champion.measure(history).currentValue()).isZero();
        assertThat(champion.measure(history).unlockedLevels(champion.thresholds())).isEmpty();
        for (SeasonPodiumAchievementRule rule : List.of(topTwo, topThree)) {
            AchievementProgress progress = rule.measure(history);
            assertThat(progress.currentValue()).as(rule.code()).isEqualTo(1);
            assertThat(progress.unlockedLevels(rule.thresholds())).as(rule.code())
                    .isEqualTo(Map.of(1, FIRST_SEASON.end()));
        }
    }

    @Test
    void should_count_third_place_only_for_top_three() {
        PlayerHistory history = history(List.of(finish(FIRST_SEASON, 3)));

        for (SeasonPodiumAchievementRule rule : List.of(champion, topTwo)) {
            AchievementProgress progress = rule.measure(history);
            assertThat(progress.currentValue()).as(rule.code()).isZero();
            assertThat(progress.unlockedLevels(rule.thresholds())).as(rule.code()).isEmpty();
        }
        assertThat(topThree.measure(history).currentValue()).isEqualTo(1);
        assertThat(topThree.measure(history).unlockedLevels(topThree.thresholds()))
                .isEqualTo(Map.of(1, FIRST_SEASON.end()));
    }

    @Test
    void should_count_seasons_at_place_or_better_with_raised_thresholds() {
        KickerSeason secondSeason = FIRST_SEASON.next();
        KickerSeason thirdSeason = secondSeason.next();
        PlayerHistory history = history(List.of(
                finish(FIRST_SEASON, 1),
                finish(secondSeason, 2),
                finish(thirdSeason, 3)
        ));

        assertThat(champion.measure(history).currentValue()).isEqualTo(1);
        assertThat(topTwo.measure(history).currentValue()).isEqualTo(2);
        assertThat(topTwo.measure(history).unlockedLevels(topTwo.thresholds()))
                .isEqualTo(Map.of(1, FIRST_SEASON.end()));
        assertThat(topThree.measure(history).currentValue()).isEqualTo(3);
        assertThat(topThree.measure(history).unlockedLevels(topThree.thresholds()))
                .isEqualTo(Map.of(1, FIRST_SEASON.end(), 2, thirdSeason.end()));
    }

    @Test
    void should_use_thresholds_of_the_brief() {
        assertThat(champion.thresholds()).containsExactly(1, 2, 3, 5, 8);
        assertThat(topTwo.thresholds()).containsExactly(1, 3, 5, 8, 12);
        assertThat(topThree.thresholds()).containsExactly(1, 3, 5, 10, 15);
    }

    @Test
    void should_return_zero_when_no_podium() {
        AchievementProgress progress = champion.measure(PlayerHistory.empty(PLAYER));

        assertThat(progress.currentValue()).isZero();
        assertThat(progress.unlockedLevels(champion.thresholds())).isEmpty();
    }

    private static List<PodiumFinish> championOf(int seasons) {
        List<PodiumFinish> finishes = new ArrayList<>();
        KickerSeason season = FIRST_SEASON;
        for (int index = 0; index < seasons; index++) {
            finishes.add(finish(season, 1));
            season = season.next();
        }
        return finishes;
    }

    private static PodiumFinish finish(KickerSeason season, int place) {
        return new PodiumFinish(season, place, season.end());
    }

    // Given in reverse order, so that the rule has to sort them by date.
    private static PlayerHistory history(List<PodiumFinish> finishes) {
        return new PlayerHistory(PLAYER, List.of(), finishes.reversed());
    }
}
