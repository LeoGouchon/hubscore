package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRow;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.impl.EloCalculatorDefault;
import com.leogouchon.hubscore.kicker_match_service.service.impl.SeasonalKickerEloService;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.repository.PlayerKickerInformationsRepository;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.testutil.TestKickerMatches;
import com.leogouchon.hubscore.testutil.TestPlayers;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SeasonalKickerEloServiceTests {
    private static final UUID ALICE_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB_ID = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID CAROL_ID = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID MATCH_1_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MATCH_2_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final Players alice = TestPlayers.alice(ALICE_ID);
    private final Players bob = TestPlayers.bob(BOB_ID);
    private final Players carol = TestPlayers.player(CAROL_ID, "Carol", "C");

    private KickerEloSeasonalRepository kickerEloSeasonalRepository;
    private PlayerService playerService;
    private SeasonalKickerEloService service;

    @BeforeEach
    void setUp() {
        kickerEloSeasonalRepository = mock(KickerEloSeasonalRepository.class);
        playerService = mock(PlayerService.class);
        service = new SeasonalKickerEloService(
                mock(EntityManager.class),
                mock(KickerMatchRepository.class),
                mock(PlayerKickerInformationsRepository.class),
                kickerEloSeasonalRepository,
                new EloCalculatorDefault(),
                playerService
        );
    }

    @Test
    void should_restart_seasonal_elo_when_season_changes() {
        service.recalculateAll(List.of(
                winTenToFive(MATCH_1_ID, alice, bob, "2026-03-10 12:00:00"),
                winTenToFive(MATCH_2_ID, alice, bob, "2026-04-10 12:00:00")
        ));

        assertThat(insertedRows()).containsExactlyInAnyOrder(
                new KickerEloSeasonalRow(MATCH_1_ID, ALICE_ID, 1500, 1513, 2026, 1),
                new KickerEloSeasonalRow(MATCH_1_ID, BOB_ID, 1500, 1487, 2026, 1),
                new KickerEloSeasonalRow(MATCH_2_ID, ALICE_ID, 1500, 1513, 2026, 2),
                new KickerEloSeasonalRow(MATCH_2_ID, BOB_ID, 1500, 1487, 2026, 2)
        );
    }

    @Test
    void should_keep_last_seasonal_elo_when_last_match_is_in_a_past_season() {
        service.recalculateAll(List.of(
                winTenToFive(MATCH_1_ID, alice, bob, "2026-03-10 12:00:00"),
                winTenToFive(MATCH_2_ID, alice, carol, "2026-04-10 12:00:00")
        ));

        verify(playerService).updateKickerCurrentSeasonalElos(
                Map.of(ALICE_ID, 1513, BOB_ID, 1487, CAROL_ID, 1487), 1500);
    }

    @Test
    void should_clear_rows_and_reset_current_seasonal_elos_when_there_is_no_match() {
        service.recalculateAll(List.of());

        verify(kickerEloSeasonalRepository).deleteAllInBatch();
        verify(playerService).updateKickerCurrentSeasonalElos(Map.of(), 1500);
    }

    private KickerMatches winTenToFive(UUID matchId, Players winner, Players loser, String createdAt) {
        KickerMatches match = TestKickerMatches.singlesMatch(matchId, winner, loser, 10, 5);
        match.setCreatedAt(Timestamp.valueOf(createdAt));
        return match;
    }

    @SuppressWarnings("unchecked")
    private List<KickerEloSeasonalRow> insertedRows() {
        ArgumentCaptor<List<KickerEloSeasonalRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(kickerEloSeasonalRepository).insertAll(captor.capture());
        return captor.getValue();
    }
}
