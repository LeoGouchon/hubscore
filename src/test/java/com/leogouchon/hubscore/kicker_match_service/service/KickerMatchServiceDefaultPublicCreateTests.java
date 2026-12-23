package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchAccessCode;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerLiveMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchWinChanceRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerMatchServiceDefault;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.user_service.entity.Users;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.singlesRequest;
import static com.leogouchon.hubscore.testutil.TestPlayers.player;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KickerMatchServiceDefaultPublicCreateTests {
    private KickerMatchRepository matchRepository;
    private PlayerService playerService;
    private KickerMatchAccessCodeService accessCodeService;
    private KickerEloRecalculationService eloRecalculationService;
    private KickerMatchServiceDefault service;

    private final Players playerA = player(UUID.randomUUID());
    private final Players playerB = player(UUID.randomUUID());
    private final KickerMatchAccessCode accessCode =
            new KickerMatchAccessCode("PUBLIC", new Users("admin@mail.com"), null);

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        playerService = mock(PlayerService.class);
        accessCodeService = mock(KickerMatchAccessCodeService.class);
        eloRecalculationService = mock(KickerEloRecalculationService.class);
        service = new KickerMatchServiceDefault(
                matchRepository,
                mock(KickerEloRepository.class),
                mock(KickerEloSeasonalRepository.class),
                playerService,
                mock(KickerMatchWinChanceRepository.class),
                accessCodeService,
                eloRecalculationService,
                mock(KickerLiveMatchRepository.class)
        );
        when(accessCodeService.getActiveCodeForUse("public")).thenReturn(accessCode);
    }

    @Test
    void should_create_match_with_code_and_mark_code_used() {
        KickerMatchRequestDTO request = singlesRequest(playerA.getId(), playerB.getId(), 10, 6);
        when(playerService.getPlayer(playerA.getId())).thenReturn(Optional.of(playerA));
        when(playerService.getPlayer(playerB.getId())).thenReturn(Optional.of(playerB));

        KickerMatches match = service.createMatchWithCode("public", request);

        assertThat(match.getCreatedBy()).isNull();
        assertThat(match.getPlayer1A()).isSameAs(playerA);
        assertThat(match.getPlayer1B()).isSameAs(playerB);
        verify(accessCodeService).getActiveCodeForUse("public");
        verify(accessCodeService).markCodeUsed(accessCode, match.getCreatedAt());
        verify(matchRepository).save(match);
        verify(eloRecalculationService).handleMatchCreated(match);
    }

    @Test
    void should_not_mark_code_used_when_match_creation_fails() {
        KickerMatchRequestDTO request = singlesRequest(playerA.getId(), playerB.getId(), 10, 6);
        when(playerService.getPlayer(playerA.getId())).thenReturn(Optional.empty());
        when(playerService.getPlayer(playerB.getId())).thenReturn(Optional.of(playerB));

        assertThatThrownBy(() -> service.createMatchWithCode("public", request))
                .isInstanceOf(IllegalArgumentException.class);

        verify(accessCodeService, never()).markCodeUsed(any(), any());
    }
}
