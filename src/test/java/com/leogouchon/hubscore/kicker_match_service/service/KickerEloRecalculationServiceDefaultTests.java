package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.KickerEloRecalculationServiceDefault;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class KickerEloRecalculationServiceDefaultTests {
    @Test
    void should_read_matches_once_and_recalculate_each_variant_then_refresh() {
        KickerMatchRepository matchRepository = mock(KickerMatchRepository.class);
        KickerEloService globalEloService = mock(KickerEloService.class);
        KickerEloService seasonalEloService = mock(KickerEloService.class);
        PlayerMatchFactsViewService playerMatchFactsViewService = mock(PlayerMatchFactsViewService.class);
        KickerEloRecalculationServiceDefault service = new KickerEloRecalculationServiceDefault(
                matchRepository,
                List.of(globalEloService, seasonalEloService),
                playerMatchFactsViewService
        );
        List<KickerMatches> matches = List.of(TestKickerMatches.singlesMatch(
                UUID.randomUUID(), TestPlayers.alice(UUID.randomUUID()), TestPlayers.bob(UUID.randomUUID()), 10, 5));
        when(matchRepository.getAllByOrderByCreatedAtAsc()).thenReturn(matches);

        service.recalculateElo();

        InOrder inOrder = inOrder(matchRepository, globalEloService, seasonalEloService, playerMatchFactsViewService);
        inOrder.verify(matchRepository).lockForEloRecalculation();
        inOrder.verify(matchRepository).getAllByOrderByCreatedAtAsc();
        inOrder.verify(globalEloService).recalculateAll(matches);
        inOrder.verify(seasonalEloService).recalculateAll(matches);
        inOrder.verify(playerMatchFactsViewService).refreshAfterCommit();
        verify(matchRepository, times(1)).getAllByOrderByCreatedAtAsc();
        verify(playerMatchFactsViewService, never()).refresh();
    }
}
