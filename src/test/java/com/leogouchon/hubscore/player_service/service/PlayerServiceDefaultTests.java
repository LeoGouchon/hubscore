package com.leogouchon.hubscore.player_service.service;

import com.leogouchon.hubscore.player_service.dto.PlayerRequestDTO;
import com.leogouchon.hubscore.player_service.entity.PlayerKickerInformations;
import com.leogouchon.hubscore.player_service.exception.PlayerInUseException;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.player_service.repository.PlayerKickerInformationsRepository;
import com.leogouchon.hubscore.player_service.repository.PlayerRepository;
import com.leogouchon.hubscore.player_service.repository.PlayerTeamRepository;
import com.leogouchon.hubscore.player_service.repository.TeamRepository;
import com.leogouchon.hubscore.player_service.service.impl.PlayerServiceDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayers.player;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PlayerServiceDefaultTests {
    private static final UUID PLAYER_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PLAYER_E = UUID.fromString("00000000-0000-0000-0000-00000000000e");
    private static final UUID PLAYER_F = UUID.fromString("00000000-0000-0000-0000-00000000000f");

    private PlayerRepository playerRepository;
    private PlayerKickerInformationsRepository kickerInformationsRepository;
    private PlayerServiceDefault service;

    @BeforeEach
    void setUp() {
        playerRepository = mock(PlayerRepository.class);
        kickerInformationsRepository = mock(PlayerKickerInformationsRepository.class);
        service = new PlayerServiceDefault(
                playerRepository,
                mock(TeamRepository.class),
                mock(PlayerTeamRepository.class),
                kickerInformationsRepository
        );
    }

    @Test
    void should_set_current_elos_and_reset_absent_players_when_updating_kicker_current_elos() {
        PlayerKickerInformations a = kickerInformations(PLAYER_A, 999, 999);
        PlayerKickerInformations e = kickerInformations(PLAYER_E, 1234, 1234);
        when(kickerInformationsRepository.findAll()).thenReturn(List.of(a, e));

        service.updateKickerCurrentElos(Map.of(PLAYER_A, 1513), 1500);

        assertThat(List.of(a, e))
                .extracting(
                        PlayerKickerInformations::getPlayerCurrentElo,
                        PlayerKickerInformations::getPlayerCurrentSeasonalElo
                )
                .containsExactly(tuple(1513, 999), tuple(1500, 1234));
    }

    @Test
    void should_set_current_seasonal_elos_and_reset_absent_players_when_updating_kicker_current_seasonal_elos() {
        PlayerKickerInformations a = kickerInformations(PLAYER_A, 999, 999);
        PlayerKickerInformations e = kickerInformations(PLAYER_E, 1234, 1234);
        when(kickerInformationsRepository.findAll()).thenReturn(List.of(a, e));

        service.updateKickerCurrentSeasonalElos(Map.of(PLAYER_A, 1487), 1500);

        assertThat(List.of(a, e))
                .extracting(
                        PlayerKickerInformations::getPlayerCurrentElo,
                        PlayerKickerInformations::getPlayerCurrentSeasonalElo
                )
                .containsExactly(tuple(999, 1487), tuple(1234, 1500));
    }

    @Test
    void should_create_kicker_informations_with_default_seasonal_elo_when_player_has_none() {
        when(kickerInformationsRepository.findAll()).thenReturn(List.of());
        when(playerRepository.getReferenceById(PLAYER_F)).thenReturn(player(PLAYER_F));

        service.updateKickerCurrentElos(Map.of(PLAYER_F, 1487), 1500);

        assertThat(savedInformations())
                .extracting(
                        informations -> informations.getPlayers().getId(),
                        PlayerKickerInformations::getPlayerCurrentElo,
                        PlayerKickerInformations::getPlayerCurrentSeasonalElo
                )
                .containsExactly(tuple(PLAYER_F, 1487, 1500));
    }

    @Test
    void should_create_kicker_informations_with_default_elo_when_player_has_none_for_seasonal_update() {
        when(kickerInformationsRepository.findAll()).thenReturn(List.of());
        when(playerRepository.getReferenceById(PLAYER_F)).thenReturn(player(PLAYER_F));

        service.updateKickerCurrentSeasonalElos(Map.of(PLAYER_F, 1513), 1500);

        assertThat(savedInformations())
                .extracting(
                        informations -> informations.getPlayers().getId(),
                        PlayerKickerInformations::getPlayerCurrentElo,
                        PlayerKickerInformations::getPlayerCurrentSeasonalElo
                )
                .containsExactly(tuple(PLAYER_F, 1500, 1513));
    }

    @Test
    void should_throw_player_not_found_when_deleting_unknown_player() {
        when(playerRepository.existsById(PLAYER_A)).thenReturn(false);

        assertThatThrownBy(() -> service.deletePlayer(PLAYER_A))
                .isInstanceOf(PlayerNotFoundException.class)
                .hasMessage("Player not found");
        verify(playerRepository, never()).deleteById(any());
    }

    @Test
    void should_throw_player_in_use_when_database_refuses_deletion() {
        when(playerRepository.existsById(PLAYER_A)).thenReturn(true);
        doThrow(new DataIntegrityViolationException("foreign key")).when(playerRepository).flush();

        assertThatThrownBy(() -> service.deletePlayer(PLAYER_A))
                .isInstanceOf(PlayerInUseException.class)
                .hasMessage("Player has matches or a linked account and cannot be deleted");
    }

    @Test
    void should_throw_illegal_argument_when_creating_player_without_name() {
        PlayerRequestDTO request = new PlayerRequestDTO(null, "Martin", List.of());

        assertThatThrownBy(() -> service.createPlayer(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Firstname and lastname must not be null");
        verify(playerRepository, never()).save(any());
    }

    @Test
    void should_throw_without_rejected_value_when_team_id_is_not_a_uuid() {
        assertThatThrownBy(() -> service.getPlayers(0, 10, null, "abc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid value for parameter 'teamId'");
        assertThatThrownBy(() -> service.getUnassociatedPlayers(null, "abc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid value for parameter 'teamId'");
        verifyNoInteractions(playerRepository);
    }

    @SuppressWarnings("unchecked")
    private List<PlayerKickerInformations> savedInformations() {
        ArgumentCaptor<List<PlayerKickerInformations>> captor = ArgumentCaptor.forClass(List.class);
        verify(kickerInformationsRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private static PlayerKickerInformations kickerInformations(UUID playerId, int elo, int seasonalElo) {
        PlayerKickerInformations informations = new PlayerKickerInformations(player(playerId));
        informations.setPlayerId(playerId);
        informations.setPlayerCurrentElo(elo);
        informations.setPlayerCurrentSeasonalElo(seasonalElo);
        return informations;
    }
}
