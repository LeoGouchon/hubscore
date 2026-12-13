package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementLevelResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPlayerAchievements;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerPlayerAchievementRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.AchievementLevelUnlockCountProjection;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.AchievementCatalog;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.EloPeakAchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.achievement.MatchesPlayedAchievementRule;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerAchievementServiceDefault;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KickerAchievementServiceDefaultTests {
    private static final UUID PLAYER_ID = UUID.randomUUID();
    private static final Instant TENTH_MATCH = Instant.parse("2025-03-04T12:31:00Z");

    private PlayerService playerService;
    private KickerPlayerAchievementRepository achievementRepository;
    private KickerEloRepository eloRepository;
    private KickerAchievementService service;

    @BeforeEach
    void setUp() {
        playerService = mock(PlayerService.class);
        achievementRepository = mock(KickerPlayerAchievementRepository.class);
        eloRepository = mock(KickerEloRepository.class);
        AchievementCatalog catalog = new AchievementCatalog(
                List.of(new EloPeakAchievementRule(), new MatchesPlayedAchievementRule()));
        service = new KickerAchievementServiceDefault(playerService, achievementRepository, eloRepository, catalog);
        // 4 players with a match, 2 of them at level 1 of MATCHES_PLAYED.
        when(eloRepository.countPlayersWithMatch()).thenReturn(4L);
        when(achievementRepository.countUnlockedPlayersByCodeAndLevel())
                .thenReturn(List.of(unlockCount("MATCHES_PLAYED", 1, 2L)));
    }

    @Test
    void should_return_catalogue_in_order_with_levels_and_dates() {
        when(playerService.getPlayer(PLAYER_ID)).thenReturn(Optional.of(alice(PLAYER_ID)));
        KickerPlayerAchievements matchesPlayed = new KickerPlayerAchievements(PLAYER_ID, "MATCHES_PLAYED");
        matchesPlayed.applyEvaluation(37, Map.of(1, TENTH_MATCH));
        when(achievementRepository.findAllByPlayerIdIn(List.of(PLAYER_ID))).thenReturn(List.of(matchesPlayed));

        List<KickerAchievementResponseDTO> achievements = service.getPlayerAchievements(PLAYER_ID);

        assertThat(achievements).extracting(KickerAchievementResponseDTO::code)
                .containsExactly("MATCHES_PLAYED", "ELO_PEAK");
        KickerAchievementResponseDTO first = achievements.get(0);
        assertThat(first.level()).isEqualTo(1);
        assertThat(first.currentValue()).isEqualTo(37);
        assertThat(first.levels()).hasSize(9);
        assertThat(first.levels().get(0)).isEqualTo(new KickerAchievementLevelResponseDTO(1, 10, TENTH_MATCH, 0.5));
        assertThat(first.levels().subList(1, 9)).extracting(KickerAchievementLevelResponseDTO::unlockedAt)
                .containsOnlyNulls();
        assertThat(first.levels().subList(1, 9)).extracting(KickerAchievementLevelResponseDTO::unlockedRatio)
                .containsOnly(0.0);
        assertThat(first.levels()).extracting(KickerAchievementLevelResponseDTO::level)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(achievements.get(1).level()).isZero();
        // Each achievement reads its own shares: nobody unlocked ELO_PEAK, even though MATCHES_PLAYED level 1 has some.
        assertThat(achievements.get(1).levels()).extracting(KickerAchievementLevelResponseDTO::unlockedRatio)
                .containsOnly(0.0);
    }

    @Test
    void should_return_empty_catalogue_when_player_has_no_achievement() {
        when(playerService.getPlayer(PLAYER_ID)).thenReturn(Optional.of(alice(PLAYER_ID)));
        when(achievementRepository.findAllByPlayerIdIn(List.of(PLAYER_ID))).thenReturn(List.of());

        List<KickerAchievementResponseDTO> achievements = service.getPlayerAchievements(PLAYER_ID);

        assertThat(achievements).extracting(KickerAchievementResponseDTO::code)
                .containsExactly("MATCHES_PLAYED", "ELO_PEAK");
        assertThat(achievements).extracting(KickerAchievementResponseDTO::level).containsOnly(0);
        assertThat(achievements.get(0).currentValue()).isZero();
        assertThat(achievements.get(1).currentValue()).isNull();
        assertThat(achievements).flatExtracting(KickerAchievementResponseDTO::levels)
                .extracting(KickerAchievementLevelResponseDTO::unlockedAt)
                .containsOnlyNulls();
        // A player without match sees the same shares as the others.
        assertThat(achievements.get(0).levels().get(0).unlockedRatio()).isEqualTo(0.5);
    }

    @Test
    void should_return_zero_ratios_when_no_player_has_match() {
        when(playerService.getPlayer(PLAYER_ID)).thenReturn(Optional.of(alice(PLAYER_ID)));
        when(achievementRepository.findAllByPlayerIdIn(List.of(PLAYER_ID))).thenReturn(List.of());
        when(eloRepository.countPlayersWithMatch()).thenReturn(0L);
        when(achievementRepository.countUnlockedPlayersByCodeAndLevel()).thenReturn(List.of());

        List<KickerAchievementResponseDTO> achievements = service.getPlayerAchievements(PLAYER_ID);

        assertThat(achievements).flatExtracting(KickerAchievementResponseDTO::levels)
                .extracting(KickerAchievementLevelResponseDTO::unlockedRatio)
                .containsOnly(0.0);
    }

    @Test
    void should_throw_not_found_when_player_is_unknown() {
        when(playerService.getPlayer(PLAYER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPlayerAchievements(PLAYER_ID))
                .isInstanceOf(PlayerNotFoundException.class)
                .hasMessage("Player not found");
        verifyNoInteractions(achievementRepository, eloRepository);
    }

    private static AchievementLevelUnlockCountProjection unlockCount(String code, int level, long playerCount) {
        return new AchievementLevelUnlockCountProjection() {
            @Override
            public String getAchievementCode() {
                return code;
            }

            @Override
            public Integer getLevel() {
                return level;
            }

            @Override
            public Long getPlayerCount() {
                return playerCount;
            }
        };
    }
}
