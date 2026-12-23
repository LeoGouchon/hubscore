package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.controller_params.PlayerFilterDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
import com.leogouchon.hubscore.user_service.entity.Users;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KickerMatchService {
    KickerMatches createMatch(@NotNull UUID player1TeamAId, @Nullable UUID player2TeamAId, @NotNull UUID player1TeamBId, @Nullable UUID player2TeamBId, Integer finalScoreA, Integer finalScoreB, Users createdByUser);

    /**
     * Creates a match from its live part, which the request must have, and stores how it went.
     *
     * @throws IllegalArgumentException if a player is unknown or a rule of the live match is broken
     * @throws KickerLiveMatchAlreadyExistsException if a match is already recorded with this live ID
     */
    KickerMatches createLiveMatch(KickerMatchRequestDTO matchRequest, Users createdByUser);

    KickerMatches createMatchWithCode(String code, KickerMatchRequestDTO matchRequest);

    void deleteMatch(UUID id);

    Page<KickerMatchResponseDTO> getMatches(int page, int size, List<UUID> playerIds, PlayerFilterDTO playerFilter, Long date, String dateOrder);

    Optional<KickerMatches> getMatch(UUID id);

    Optional<KickerMatchResponseDTO> getMatchResponseDTO(UUID id);

    void recalculateElo();
}
