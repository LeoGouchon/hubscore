package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.PlayerMatchHistoryProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.SeasonPodiumProjection;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementCatalog;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementProgress;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.MatchesPlayedAchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.PlayerHistory;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.SeasonChampionAchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerAchievementEvaluationServiceDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.leogouchon.hubscore.testutil.TestPlayedMatches.at;
import static com.leogouchon.hubscore.testutil.TestPlayedMatches.historyRow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KickerAchievementEvaluationServiceDefaultTests {
    private static final Instant NOW = Instant.parse("2026-05-15T12:00:00Z");
    private static final LocalDateTime CURRENT_SEASON_START = LocalDateTime.of(2026, 4, 1, 0, 0);
    private static final KickerSeason Q1_2026 = new KickerSeason(2026, 1);
    private static final KickerSeason Q4_2025 = new KickerSeason(2025, 4);

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    private KickerMatchRepository matchRepository;
    private KickerEloRepository eloRepository;
    private KickerEloSeasonalRepository eloSeasonalRepository;
    private KickerPlayerAchievementRepository achievementRepository;

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        eloRepository = mock(KickerEloRepository.class);
        eloSeasonalRepository = mock(KickerEloSeasonalRepository.class);
        achievementRepository = mock(KickerPlayerAchievementRepository.class);
    }

    @Test
    void should_lock_before_reading() {
        service().evaluatePlayers(List.of(a));

        InOrder order = inOrder(matchRepository, eloSeasonalRepository, eloRepository, achievementRepository);
        order.verify(matchRepository).lockForEloRecalculation();
        order.verify(eloSeasonalRepository).findSeasonPodiums(any(), anyInt());
        order.verify(eloRepository).findMatchHistoryByPlayerIdIn(anyCollection());
        order.verify(achievementRepository).findAllByPlayerIdIn(anyCollection());
    }

    @Test
    void should_create_achievements_with_level_dated_from_tenth_match() {
        when(eloRepository.findMatchHistoryByPlayerIdIn(anyCollection())).thenReturn(matchesOf(a, 10));

        service().evaluatePlayers(List.of(a));

        Map<String, KickerPlayerAchievements> saved = savedAchievements();
        assertThat(saved).containsOnlyKeys("MATCHES_PLAYED", "SEASON_CHAMPION");
        assertThat(saved.get("MATCHES_PLAYED").getPlayerId()).isEqualTo(a);
        assertThat(saved.get("MATCHES_PLAYED").getCurrentValue()).isEqualTo(10);
        assertThat(saved.get("MATCHES_PLAYED").getUnlockedLevels()).isEqualTo(Map.of(1, at(10)));
        assertThat(saved.get("SEASON_CHAMPION").getCurrentValue()).isZero();
        assertThat(saved.get("SEASON_CHAMPION").getUnlockedLevels()).isEmpty();
    }

    @Test
    void should_remove_level_and_redate_when_history_is_corrected() {
        KickerPlayerAchievements matchesPlayed = new KickerPlayerAchievements(a, "MATCHES_PLAYED");
        matchesPlayed.applyEvaluation(50, Map.of(1, at(10), 2, at(50)));
        when(achievementRepository.findAllByPlayerIdIn(anyCollection())).thenReturn(List.of(matchesPlayed));
        // The first match was deleted: the history now starts on day 2.
        List<PlayerMatchHistoryProjection> corrected = IntStream.rangeClosed(2, 50)
                .mapToObj(day -> row(a, day))
                .toList();
        when(eloRepository.findMatchHistoryByPlayerIdIn(anyCollection())).thenReturn(corrected);

        service().evaluatePlayers(List.of(a));

        assertThat(matchesPlayed.getCurrentValue()).isEqualTo(49);
        assertThat(matchesPlayed.getUnlockedLevels()).isEqualTo(Map.of(1, at(11)));
        assertThat(savedAchievements()).containsOnlyKeys("SEASON_CHAMPION");
    }

    @Test
    void should_realign_levels_when_thresholds_change() {
        KickerPlayerAchievements raised = new KickerPlayerAchievements(a, "MATCHES_PLAYED");
        raised.applyEvaluation(60, Map.of(1, at(10), 2, at(25)));
        KickerPlayerAchievements removed = new KickerPlayerAchievements(b, "MATCHES_PLAYED");
        removed.applyEvaluation(12, Map.of(1, at(10)));
        when(achievementRepository.findAllByPlayerIdIn(anyCollection())).thenReturn(List.of(raised, removed));
        List<PlayerMatchHistoryProjection> history = new ArrayList<>(matchesOf(a, 60));
        history.addAll(matchesOf(b, 12));
        when(eloRepository.findMatchHistoryByPlayerIdIn(anyCollection())).thenReturn(history);

        service(new MatchesPlayedRuleWithThresholds(List.of(20, 50))).evaluatePlayers(List.of(a, b));

        assertThat(raised.getUnlockedLevels()).isEqualTo(Map.of(1, at(20), 2, at(50)));
        assertThat(removed.getCurrentValue()).isEqualTo(12);
        assertThat(removed.getUnlockedLevels()).isEmpty();
    }

    @Test
    void should_not_write_when_evaluated_twice() {
        when(eloRepository.findMatchHistoryByPlayerIdIn(anyCollection())).thenReturn(matchesOf(a, 10));
        service().evaluatePlayers(List.of(a));
        List<KickerPlayerAchievements> firstEvaluation = List.copyOf(savedAchievements().values());
        Map<String, Object> stateAfterFirst = state(firstEvaluation);
        when(achievementRepository.findAllByPlayerIdIn(anyCollection())).thenReturn(firstEvaluation);

        service().evaluatePlayers(List.of(a));

        verify(achievementRepository).saveAll(anyIterable());
        verify(achievementRepository, never()).deleteAll(anyIterable());
        assertThat(state(firstEvaluation)).isEqualTo(stateAfterFirst);
    }

    @Test
    void should_load_only_given_players() {
        service().evaluatePlayers(List.of(a, b));

        verify(eloRepository).findMatchHistoryByPlayerIdIn(Set.of(a, b));
        verify(achievementRepository).findAllByPlayerIdIn(Set.of(a, b));
        verify(eloRepository, never()).findAllMatchHistory();
        verify(achievementRepository, never()).findAll();
    }

    @Test
    void should_not_query_when_no_player_is_given() {
        service().evaluatePlayers(List.of());

        verifyNoInteractions(matchRepository, eloRepository, eloSeasonalRepository, achievementRepository);
    }

    @Test
    void should_evaluate_players_with_match_or_achievement_and_delete_unknown_codes_when_evaluating_all() {
        when(eloRepository.findAllMatchHistory()).thenReturn(matchesOf(a, 3));
        KickerPlayerAchievements withoutMatch = new KickerPlayerAchievements(b, "MATCHES_PLAYED");
        withoutMatch.applyEvaluation(12, Map.of(1, at(10)));
        KickerPlayerAchievements unknownCode = new KickerPlayerAchievements(a, "REMOVED_ACHIEVEMENT");
        when(achievementRepository.findAll()).thenReturn(List.of(withoutMatch, unknownCode));

        service().evaluateAllPlayers();

        assertThat(withoutMatch.getCurrentValue()).isZero();
        assertThat(withoutMatch.getUnlockedLevels()).isEmpty();
        ArgumentCaptor<Iterable<KickerPlayerAchievements>> saved = savedCaptor();
        verify(achievementRepository).saveAll(saved.capture());
        assertThat(saved.getValue())
                .extracting(KickerPlayerAchievements::getPlayerId, KickerPlayerAchievements::getAchievementCode)
                .containsExactlyInAnyOrder(
                        tuple(a, "MATCHES_PLAYED"),
                        tuple(a, "SEASON_CHAMPION"),
                        tuple(b, "SEASON_CHAMPION")
                );
        verify(achievementRepository).deleteAll(List.of(unknownCode));
        verify(eloRepository, never()).findMatchHistoryByPlayerIdIn(anyCollection());
    }

    @Test
    void should_award_last_finished_season_podium_dated_at_season_end() {
        when(eloSeasonalRepository.findSeasonPodiums(any(), anyInt())).thenReturn(List.of(
                podium(a, Q1_2026, 1),
                podium(b, Q1_2026, 1),
                podium(c, Q1_2026, 3),
                podium(d, Q4_2025, 1)
        ));

        service().evaluateLastFinishedSeasonPodium();

        verify(eloRepository).findMatchHistoryByPlayerIdIn(Set.of(a, b, c));
        verify(achievementRepository).findAllByPlayerIdIn(Set.of(a, b, c));
        Map<UUID, KickerPlayerAchievements> champions = savedAchievementsOf("SEASON_CHAMPION");
        assertThat(champions).containsOnlyKeys(a, b, c);
        assertThat(champions.get(a).getCurrentValue()).isEqualTo(1);
        assertThat(champions.get(a).getUnlockedLevels()).isEqualTo(Map.of(1, Q1_2026.end()));
        assertThat(champions.get(c).getCurrentValue()).isZero();
    }

    @Test
    void should_award_podium_of_season_ending_at_current_instant() {
        Instant secondSeasonStart = new KickerSeason(2026, 2).start().atZone(ZoneId.systemDefault()).toInstant();
        when(eloSeasonalRepository.findSeasonPodiums(any(), anyInt())).thenReturn(List.of(podium(a, Q1_2026, 1)));

        service(Clock.fixed(secondSeasonStart, ZoneOffset.UTC)).evaluateLastFinishedSeasonPodium();

        verify(eloSeasonalRepository).findSeasonPodiums(CURRENT_SEASON_START, 10);
        assertThat(savedAchievementsOf("SEASON_CHAMPION").get(a).getUnlockedLevels())
                .isEqualTo(Map.of(1, secondSeasonStart));
    }

    @Test
    void should_exclude_current_season_from_podiums() {
        service().evaluateAllPlayers();

        verify(eloSeasonalRepository).findSeasonPodiums(CURRENT_SEASON_START, 10);
    }

    private KickerAchievementEvaluationServiceDefault service() {
        return service(Clock.fixed(NOW, ZoneOffset.UTC), new MatchesPlayedAchievementRule());
    }

    private KickerAchievementEvaluationServiceDefault service(AchievementRule matchesPlayedRule) {
        return service(Clock.fixed(NOW, ZoneOffset.UTC), matchesPlayedRule);
    }

    private KickerAchievementEvaluationServiceDefault service(Clock clock) {
        return service(clock, new MatchesPlayedAchievementRule());
    }

    private KickerAchievementEvaluationServiceDefault service(Clock clock, AchievementRule matchesPlayedRule) {
        AchievementCatalog catalog = new AchievementCatalog(
                List.of(matchesPlayedRule, new SeasonChampionAchievementRule()));
        return new KickerAchievementEvaluationServiceDefault(matchRepository, eloRepository, eloSeasonalRepository,
                achievementRepository, catalog, clock);
    }

    private Map<String, KickerPlayerAchievements> savedAchievements() {
        ArgumentCaptor<Iterable<KickerPlayerAchievements>> saved = savedCaptor();
        verify(achievementRepository).saveAll(saved.capture());
        List<KickerPlayerAchievements> achievements = new ArrayList<>();
        saved.getValue().forEach(achievements::add);
        return achievements.stream()
                .collect(Collectors.toMap(KickerPlayerAchievements::getAchievementCode, Function.identity()));
    }

    private Map<UUID, KickerPlayerAchievements> savedAchievementsOf(String code) {
        ArgumentCaptor<Iterable<KickerPlayerAchievements>> saved = savedCaptor();
        verify(achievementRepository).saveAll(saved.capture());
        List<KickerPlayerAchievements> achievements = new ArrayList<>();
        saved.getValue().forEach(achievements::add);
        return achievements.stream()
                .filter(achievement -> achievement.getAchievementCode().equals(code))
                .collect(Collectors.toMap(KickerPlayerAchievements::getPlayerId, Function.identity()));
    }

    private static Map<String, Object> state(List<KickerPlayerAchievements> achievements) {
        return achievements.stream().collect(Collectors.toMap(
                KickerPlayerAchievements::getAchievementCode,
                achievement -> List.of(achievement.getCurrentValue(), Map.copyOf(achievement.getUnlockedLevels()))
        ));
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Iterable<KickerPlayerAchievements>> savedCaptor() {
        return ArgumentCaptor.forClass(Iterable.class);
    }

    // One singles win a day from day 1, against a new opponent.
    private static List<PlayerMatchHistoryProjection> matchesOf(UUID player, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(day -> row(player, day)).toList();
    }

    private static PlayerMatchHistoryProjection row(UUID player, int day) {
        return historyRow(player, UUID.randomUUID(), at(day), player, null, UUID.randomUUID(), null, 10, 5, 1500);
    }

    private static SeasonPodiumProjection podium(UUID player, KickerSeason season, int place) {
        return new SeasonPodiumProjection() {
            @Override
            public UUID getPlayerId() {
                return player;
            }

            @Override
            public Integer getSeasonYear() {
                return season.year();
            }

            @Override
            public Integer getSeasonQuarter() {
                return season.quarter();
            }

            @Override
            public Integer getPlace() {
                return place;
            }
        };
    }

    // The catalogue of a later deployment, where the thresholds of MATCHES_PLAYED changed.
    private record MatchesPlayedRuleWithThresholds(List<Integer> thresholds) implements AchievementRule {
        @Override
        public String code() {
            return "MATCHES_PLAYED";
        }

        @Override
        public AchievementProgress measure(PlayerHistory history) {
            return new MatchesPlayedAchievementRule().measure(history);
        }
    }
}
