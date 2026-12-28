package com.leogouchon.hubscore.player_service.repository;

import com.leogouchon.hubscore.player_service.entity.PlayerTeam;
import com.leogouchon.hubscore.player_service.entity.PlayerTeamId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface PlayerTeamRepository extends JpaRepository<PlayerTeam, PlayerTeamId> {
    void deleteByIdPlayerId(UUID playerId);
}
