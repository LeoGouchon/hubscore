package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AchievementCatalogTests {

    @Test
    void should_list_rules_in_order() {
        AchievementCatalog catalog = new AchievementCatalog(List.of(
                new DistinctPartnersAchievementRule(),
                new MatchesPlayedAchievementRule(),
                new WinsAchievementRule()
        ));

        assertThat(catalog.rules()).extracting(AchievementRule::code)
                .containsExactly("MATCHES_PLAYED", "WINS", "DISTINCT_PARTNERS");
        assertThat(catalog.contains("WINS")).isTrue();
        assertThat(catalog.contains("UNKNOWN")).isFalse();
    }

    @Test
    void should_list_catalogue_in_order() {
        AchievementCatalog catalog = new AchievementCatalog(List.of(
                new SeasonTopThreeAchievementRule(),
                new EloPeakAchievementRule(),
                new WinsAchievementRule(),
                new SeasonChampionAchievementRule(),
                new DistinctPartnersAchievementRule(),
                new SeasonTopTwoAchievementRule(),
                new MatchesPlayedAchievementRule()
        ));

        assertThat(catalog.rules()).extracting(AchievementRule::code).containsExactly(
                "MATCHES_PLAYED",
                "WINS",
                "DISTINCT_PARTNERS",
                "ELO_PEAK",
                "SEASON_CHAMPION",
                "SEASON_TOP_TWO",
                "SEASON_TOP_THREE"
        );
    }

    @Test
    void should_reject_duplicate_codes() {
        List<AchievementRule> rules = List.of(new WinsAchievementRule(), new FixedRule("WINS", List.of(1, 2)));

        assertThatThrownBy(() -> new AchievementCatalog(rules))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("WINS");
    }

    @Test
    void should_reject_thresholds_not_strictly_increasing() {
        List<AchievementRule> equalThresholds = List.of(new FixedRule("EQUAL", List.of(10, 10)));
        List<AchievementRule> decreasingThresholds = List.of(new FixedRule("DECREASING", List.of(10, 5)));
        List<AchievementRule> noThreshold = List.of(new FixedRule("EMPTY", List.of()));

        assertThatThrownBy(() -> new AchievementCatalog(equalThresholds))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("EQUAL");
        assertThatThrownBy(() -> new AchievementCatalog(decreasingThresholds))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DECREASING");
        assertThatThrownBy(() -> new AchievementCatalog(noThreshold))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("EMPTY");
    }

    private record FixedRule(String code, List<Integer> thresholds) implements AchievementRule {
        @Override
        public AchievementProgress measure(PlayerHistory history) {
            return new AchievementProgress(0, List.of());
        }
    }
}
