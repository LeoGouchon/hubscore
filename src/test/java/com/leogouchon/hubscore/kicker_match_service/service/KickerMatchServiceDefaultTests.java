package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerLiveMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchWinChanceRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerMatchServiceDefault;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KickerMatchServiceDefaultTests {
    private static final UUID MATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private KickerMatchRepository matchRepository;
    private PlayerService playerService;
    private KickerMatchWinChanceRepository winChanceRepository;
    private KickerEloRecalculationService eloRecalculationService;
    private KickerMatchServiceDefault service;

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        playerService = mock(PlayerService.class);
        winChanceRepository = mock(KickerMatchWinChanceRepository.class);
        eloRecalculationService = mock(KickerEloRecalculationService.class);
        service = new KickerMatchServiceDefault(
                matchRepository,
                mock(KickerEloRepository.class),
                mock(KickerEloSeasonalRepository.class),
                playerService,
                winChanceRepository,
                mock(KickerMatchAccessCodeService.class),
                eloRecalculationService,
                mock(KickerLiveMatchRepository.class)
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
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(matchRepository).save(match);
        inOrder.verify(eloRecalculationService).handleMatchCreated(match);
        verifyNoMoreInteractions(eloRecalculationService);
    }

    @Test
    void should_not_lock_matches_when_players_are_invalid() {
        UUID unknown = UUID.randomUUID();
        when(playerService.getPlayer(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createMatch(unknown, null, unknown, null, 10, 7, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(matchRepository, never()).lockForEloRecalculation();
        verify(matchRepository, never()).save(any());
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
    void should_read_stored_win_chance_when_listing_matches() {
        KickerMatches match = givenListedMatch();
        when(winChanceRepository.findAllById(List.of(MATCH_ID))).thenReturn(List.of(new KickerMatchWinChances(MATCH_ID, 0.73)));

        KickerMatchResponseDTO listed = service.getMatches(0, 10, null, null, null, null).getContent().getFirst();

        assertThat(listed.getId()).isEqualTo(match.getId());
        assertThat(listed.getWinChanceTeamA()).isCloseTo(0.73, within(1e-12));
        assertThat(listed.getWinChanceTeamB()).isCloseTo(0.27, within(1e-12));
        verifyNoInteractions(eloRecalculationService);
    }

    @Test
    void should_return_null_win_chances_when_row_is_missing() {
        givenListedMatch();
        when(winChanceRepository.findAllById(List.of(MATCH_ID))).thenReturn(List.of());

        KickerMatchResponseDTO listed = service.getMatches(0, 10, null, null, null, null).getContent().getFirst();

        assertThat(listed.getWinChanceTeamA()).isNull();
        assertThat(listed.getWinChanceTeamB()).isNull();
    }

    @Test
    void should_read_stored_win_chance_for_match_detail() {
        KickerMatches match = TestKickerMatches.singlesMatch(
                MATCH_ID, TestPlayers.alice(UUID.randomUUID()), TestPlayers.bob(UUID.randomUUID()), 10, 5);
        when(matchRepository.findById(MATCH_ID)).thenReturn(Optional.of(match));
        when(winChanceRepository.findById(MATCH_ID)).thenReturn(Optional.of(new KickerMatchWinChances(MATCH_ID, 0.73)));

        KickerMatchResponseDTO detail = service.getMatchResponseDTO(MATCH_ID).orElseThrow();

        assertThat(detail.getWinChanceTeamA()).isCloseTo(0.73, within(1e-12));
        assertThat(detail.getWinChanceTeamB()).isCloseTo(0.27, within(1e-12));
        verifyNoInteractions(eloRecalculationService);
    }

    @Test
    void should_return_same_win_chance_whatever_filter_page_and_order() {
        KickerMatches match = givenListedMatch();
        when(winChanceRepository.findAllById(anyList())).thenReturn(List.of(new KickerMatchWinChances(MATCH_ID, 0.73)));

        KickerMatchResponseDTO first = service.getMatches(0, 10, null, null, null, "ascend").getContent().getFirst();
        KickerMatchResponseDTO second = service.getMatches(3, 2, List.of(match.getPlayer1A().getId()), null, null,
                "descend").getContent().getFirst();

        assertThat(second.getWinChanceTeamA()).isEqualTo(first.getWinChanceTeamA()).isEqualTo(0.73);
        assertThat(second.getWinChanceTeamB()).isEqualTo(first.getWinChanceTeamB());
    }

    @Test
    void should_sort_matches_by_date_then_id_when_listing() {
        givenListedMatch();

        service.getMatches(0, 10, null, null, null, "ascend");
        service.getMatches(0, 10, null, null, null, "descend");

        ArgumentCaptor<Pageable> pageables = ArgumentCaptor.forClass(Pageable.class);
        verify(matchRepository, times(2)).findAll(any(Specification.class), pageables.capture());
        assertThat(pageables.getAllValues()).extracting(Pageable::getSort).containsExactly(
                Sort.by(Sort.Direction.ASC, "createdAt", "id"),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    @Test
    void should_throw_not_found_and_not_recalculate_when_match_is_missing() {
        when(matchRepository.findById(MATCH_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteMatch(MATCH_ID)).isInstanceOf(EntityNotFoundException.class);
        verify(matchRepository, never()).delete(any(KickerMatches.class));
        verifyNoInteractions(eloRecalculationService);
    }

    // Whatever the filter, page and order asked, the repository returns this match alone.
    @SuppressWarnings("unchecked")
    private KickerMatches givenListedMatch() {
        KickerMatches match = TestKickerMatches.singlesMatch(
                MATCH_ID, TestPlayers.alice(UUID.randomUUID()), TestPlayers.bob(UUID.randomUUID()), 10, 5);
        when(matchRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(match), invocation.getArgument(1, Pageable.class), 1));
        return match;
    }
}
