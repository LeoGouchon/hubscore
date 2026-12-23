package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEvent;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.A;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.goal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.liveRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.request;
import static com.leogouchon.hubscore.testutil.TestPlayers.player;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KickerMatchServiceDefaultLiveMatchTests {
    private static final UUID LIVE_ID = UUID.randomUUID();

    private KickerMatchRepository matchRepository;
    private KickerLiveMatchRepository liveMatchRepository;
    private PlayerService playerService;
    private KickerEloRecalculationService eloRecalculationService;
    private KickerMatchServiceDefault service;

    private final Players attackerA = player(UUID.randomUUID());
    private final Players defenderA = player(UUID.randomUUID());
    private final Players attackerB = player(UUID.randomUUID());
    private final Players defenderB = player(UUID.randomUUID());
    private final Users author = new Users("author@mail.com");

    @BeforeEach
    void setUp() {
        matchRepository = mock(KickerMatchRepository.class);
        liveMatchRepository = mock(KickerLiveMatchRepository.class);
        playerService = mock(PlayerService.class);
        eloRecalculationService = mock(KickerEloRecalculationService.class);
        service = new KickerMatchServiceDefault(
                matchRepository,
                mock(KickerEloRepository.class),
                mock(KickerEloSeasonalRepository.class),
                playerService,
                mock(KickerMatchWinChanceRepository.class),
                mock(KickerMatchAccessCodeService.class),
                eloRecalculationService,
                liveMatchRepository
        );
        when(playerService.getPlayer(any())).thenReturn(Optional.empty());
        for (Players player : List.of(attackerA, defenderA, attackerB, defenderB)) {
            when(playerService.getPlayer(player.getId())).thenReturn(Optional.of(player));
        }
    }

    @Test
    void should_save_match_then_live_match_then_update_elo() {
        KickerMatches match = service.createLiveMatch(doublesRequest(10), author);

        assertThat(match.getCreatedBy()).isSameAs(author);
        assertThat(match.getPlayer2B()).isSameAs(defenderB);
        assertThat(match.getScoreA()).isEqualTo(10);
        assertThat(match.getScoreB()).isZero();
        ArgumentCaptor<KickerLiveMatches> liveMatch = ArgumentCaptor.forClass(KickerLiveMatches.class);
        InOrder inOrder = inOrder(matchRepository, liveMatchRepository, eloRecalculationService);
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(liveMatchRepository).existsBySubmissionId(LIVE_ID);
        inOrder.verify(matchRepository).save(match);
        inOrder.verify(liveMatchRepository).save(liveMatch.capture());
        inOrder.verify(eloRecalculationService).handleMatchCreated(match);
        assertThat(liveMatch.getValue().getMatch()).isSameAs(match);
        assertThat(liveMatch.getValue().getSubmissionId()).isEqualTo(LIVE_ID);
        assertThat(liveMatch.getValue().getStartingAttackerAId()).isEqualTo(attackerA.getId());
        assertThat(liveMatch.getValue().getStartingAttackerBId()).isEqualTo(attackerB.getId());
        assertThat(liveMatch.getValue().getEvents()).hasSize(10)
                .extracting(KickerLiveMatchEvent::getPosition).containsOnly(KickerPosition.DEFENDER);
    }

    @Test
    void should_reject_unknown_second_players() {
        KickerMatchRequestDTO request = liveRequest(
                request(attackerA.getId(), UUID.randomUUID(), attackerB.getId(), UUID.randomUUID(), 10, 0),
                LIVE_ID, null, null, Collections.nCopies(10, goal(A, attackerA.getId(), 0)));

        assertThatThrownBy(() -> service.createLiveMatch(request, author))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown player");

        verifyNoInteractions(matchRepository, liveMatchRepository, eloRecalculationService);
    }

    @Test
    void should_reject_known_live_id() {
        when(liveMatchRepository.existsBySubmissionId(LIVE_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createLiveMatch(doublesRequest(10), author))
                .isInstanceOf(KickerLiveMatchAlreadyExistsException.class)
                .hasMessage("Live match already recorded");

        verify(matchRepository, never()).save(any());
        verify(liveMatchRepository, never()).save(any());
        verifyNoInteractions(eloRecalculationService);
    }

    @Test
    void should_reject_invalid_content_before_checking_live_id() {
        assertThatThrownBy(() -> service.createLiveMatch(doublesRequest(9), author))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The score does not match the events");

        verifyNoInteractions(matchRepository, liveMatchRepository, eloRecalculationService);
    }

    @Test
    void should_reject_duplicate_player_in_doubles_before_checking_live_id() {
        KickerMatchRequestDTO request = liveRequest(
                request(attackerA.getId(), attackerA.getId(), attackerB.getId(), attackerB.getId(), 10, 0),
                LIVE_ID, attackerA.getId(), attackerB.getId(),
                Collections.nCopies(10, goal(A, attackerA.getId(), 0)));

        assertThatThrownBy(() -> service.createLiveMatch(request, author))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Players must be unique (2 or 4 distinct players)");

        verifyNoInteractions(matchRepository, liveMatchRepository, eloRecalculationService);
    }

    // 10 goals of the defender of team A, whatever the announced score
    private KickerMatchRequestDTO doublesRequest(int scoreA) {
        return liveRequest(
                request(attackerA.getId(), defenderA.getId(), attackerB.getId(), defenderB.getId(), scoreA, 0),
                LIVE_ID, attackerA.getId(), attackerB.getId(),
                Collections.nCopies(10, goal(A, defenderA.getId(), 0)));
    }
}
