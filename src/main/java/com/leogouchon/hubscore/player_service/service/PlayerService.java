package com.leogouchon.hubscore.player_service.service;

import com.leogouchon.hubscore.player_service.dto.PlayerRequestDTO;
import com.leogouchon.hubscore.player_service.entity.Players;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlayerService {
    Page<Players> getPlayers(int page, int size, String sport, String teamId);

    Optional<Players> getPlayer(UUID id);

    Players createPlayer(PlayerRequestDTO player);

    void deletePlayer(UUID id);

    List<Players> getUnassociatedPlayers(String sport, String teamId);

    void updateKickerCurrentElos(Map<UUID, Integer> currentElos, int defaultElo);

    void updateKickerCurrentSeasonalElos(Map<UUID, Integer> currentSeasonalElos, int defaultElo);
}
