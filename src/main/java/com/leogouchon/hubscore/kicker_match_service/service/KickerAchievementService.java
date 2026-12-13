package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;

import java.util.List;
import java.util.UUID;

public interface KickerAchievementService {

    /**
     * Reads the stored achievements of a player, without evaluating anything. Each level carries the share of players
     * with at least one match who unlocked it.
     *
     * @return one entry per achievement of the catalogue, in catalogue order, unlocked or not
     * @throws com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException if the player does not exist
     */
    List<KickerAchievementResponseDTO> getPlayerAchievements(UUID playerId);
}
