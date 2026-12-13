package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerMatchServiceDefault;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KickerMatchServiceDefaultTests {
    private static final UUID MATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private KickerMatchRepository matchRepository;
    private PlayerService playerService;
    private KickerEloRecalculationService eloRecalculationService;
    private KickerMatchServiceDefault service;

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        playerService = mock(PlayerService.class);
        eloRecalculationService = mock(KickerEloRecalculationService.class);
        service = new KickerMatchServiceDefault(
                matchRepository,
                mock(KickerEloRepository.class),
                mock(KickerEloSeasonalRepository.class),
                playerService,
                mock(EloCalculatorService.class),
                mock(KickerMatchAccessCodeService.class),
                eloRecalculationService
        );
    }

    @Test
    void should_create_match_through_facade() {
        Players alice = TestPlayers.alice(UUID.randomUUID());
        Players bob = TestPlayers.bob(UUID.randomUUID());
        when(playerService.getPlayer(alice.getId())).thenReturn(Optional.of(alice));
        when(playerService.getPlayer(bob.getId())).thenReturn(Optional.of(bob));

        KickerMatches match = service.createMatch(alice.getId(), null, bob.getId(), null, 10, 7, null);

        assertThat(match.getPlayer1A()).isSameAs(alice);
        assertThat(match.getPlayer1B()).isSameAs(bob);
        InOrder inOrder = inOrder(matchRepository, eloRecalculationService);
        inOrder.verify(matchRepository).save(match);
        inOrder.verify(eloRecalculationService).handleMatchCreated(match);
        verifyNoMoreInteractions(eloRecalculationService);
    }

    @Test
    void should_flush_deletion_before_recalculating_elo_when_match_exists() {
        KickerMatches match = TestKickerMatches.singlesMatch(
                MATCH_ID, TestPlayers.alice(UUID.randomUUID()), TestPlayers.bob(UUID.randomUUID()), 10, 5);
        when(matchRepository.findById(MATCH_ID)).thenReturn(Optional.of(match));

        service.deleteMatch(MATCH_ID);

        InOrder inOrder = inOrder(matchRepository, eloRecalculationService);
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(matchRepository).findById(MATCH_ID);
        inOrder.verify(matchRepository).delete(match);
        inOrder.verify(matchRepository).flush();
        inOrder.verify(eloRecalculationService).recalculateElo();
    }

    @Test
    void should_throw_not_found_and_not_recalculate_when_match_is_missing() {
        when(matchRepository.findById(MATCH_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteMatch(MATCH_ID)).isInstanceOf(EntityNotFoundException.class);
        verify(matchRepository, never()).delete(any(KickerMatches.class));
        verifyNoInteractions(eloRecalculationService);
    }
}
