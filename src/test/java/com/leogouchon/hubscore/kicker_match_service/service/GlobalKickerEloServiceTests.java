package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRow;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.EloCalculatorDefault;
import com.leogouchon.hubscore.kicker_match_service.service.impl.GlobalKickerEloService;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.repository.PlayerKickerInformationsRepository;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GlobalKickerEloServiceTests {
    private static final UUID ALICE_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB_ID = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID MATCH_1_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MATCH_2_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final Players alice = TestPlayers.alice(ALICE_ID);
    private final Players bob = TestPlayers.bob(BOB_ID);

    private KickerEloRepository kickerEloRepository;
    private PlayerService playerService;
    private GlobalKickerEloService service;

    @BeforeEach
    void setUp() {
        kickerEloRepository = mock(KickerEloRepository.class);
        playerService = mock(PlayerService.class);
        service = new GlobalKickerEloService(
                new EloCalculatorDefault(),
                kickerEloRepository,
                mock(PlayerKickerInformationsRepository.class),
                mock(KickerMatchRepository.class),
                playerService
        );
    }

    @Test
    void should_start_at_initial_elo_when_player_has_no_history() {
        service.recalculateAll(List.of(aliceBeatsBob(MATCH_1_ID, "2026-03-10 12:00:00")));

        assertThat(insertedRows()).containsExactlyInAnyOrder(
                new KickerEloRow(MATCH_1_ID, ALICE_ID, 1500, 1513),
                new KickerEloRow(MATCH_1_ID, BOB_ID, 1500, 1487)
        );
    }

    @Test
    void should_continue_global_elo_when_season_changes() {
        service.recalculateAll(List.of(
                aliceBeatsBob(MATCH_1_ID, "2026-03-10 12:00:00"),
                aliceBeatsBob(MATCH_2_ID, "2026-04-10 12:00:00")
        ));

        assertThat(insertedRows()).filteredOn(row -> row.matchId().equals(MATCH_2_ID)).containsExactlyInAnyOrder(
                new KickerEloRow(MATCH_2_ID, ALICE_ID, 1513, 1525),
                new KickerEloRow(MATCH_2_ID, BOB_ID, 1487, 1475)
        );
        verify(playerService).updateKickerCurrentElos(Map.of(ALICE_ID, 1525, BOB_ID, 1475), 1500);
    }

    @Test
    void should_clear_rows_and_reset_current_elos_when_there_is_no_match() {
        service.recalculateAll(List.of());

        verify(kickerEloRepository).deleteAllInBatch();
        verify(playerService).updateKickerCurrentElos(Map.of(), 1500);
    }

    @Test
    void should_delete_old_rows_before_inserting_new_ones() {
        service.recalculateAll(List.of(aliceBeatsBob(MATCH_1_ID, "2026-03-10 12:00:00")));

        InOrder inOrder = inOrder(kickerEloRepository);
        inOrder.verify(kickerEloRepository).deleteAllInBatch();
        inOrder.verify(kickerEloRepository).insertAll(anyList());
    }

    private KickerMatches aliceBeatsBob(UUID matchId, String createdAt) {
        KickerMatches match = TestKickerMatches.singlesMatch(matchId, alice, bob, 10, 5);
        match.setCreatedAt(Timestamp.valueOf(createdAt));
        return match;
    }

    @SuppressWarnings("unchecked")
    private List<KickerEloRow> insertedRows() {
        ArgumentCaptor<List<KickerEloRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(kickerEloRepository).insertAll(captor.capture());
        return captor.getValue();
    }
}
