package com.leogouchon.hubscore.player_service.service.impl;

import com.leogouchon.hubscore.player_service.dto.PlayerRequestDTO;
import com.leogouchon.hubscore.player_service.entity.PlayerKickerInformations;
import com.leogouchon.hubscore.player_service.entity.PlayerTeam;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.entity.Teams;
import com.leogouchon.hubscore.player_service.exception.PlayerInUseException;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.player_service.repository.PlayerKickerInformationsRepository;
import com.leogouchon.hubscore.player_service.repository.PlayerRepository;
import com.leogouchon.hubscore.player_service.repository.PlayerTeamRepository;
import com.leogouchon.hubscore.player_service.repository.TeamRepository;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.player_service.specification.PlayerSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

@Service
public class PlayerServiceDefault implements PlayerService {

    private final PlayerRepository playerRepository;
    private final TeamRepository teamRepository;
    private final PlayerTeamRepository playerTeamRepository;
    private final PlayerKickerInformationsRepository playerKickerInformationsRepository;

    @Autowired
    public PlayerServiceDefault(
            PlayerRepository playerRepository,
            TeamRepository teamRepository,
            PlayerTeamRepository playerTeamRepository,
            PlayerKickerInformationsRepository playerKickerInformationsRepository
    ) {
        this.playerRepository = playerRepository;
        this.teamRepository = teamRepository;
        this.playerTeamRepository = playerTeamRepository;
        this.playerKickerInformationsRepository = playerKickerInformationsRepository;
    }

    public Page<Players> getPlayers(int page, int size, String sport, String teamId) {
        Specification<Players> spec = (root, query, cb) -> cb.conjunction();

        if (sport != null && !sport.isBlank()) {
            spec = spec.and(PlayerSpecifications.bySport(sport));
        }

        if (isValidUuid(teamId)) {
            spec = spec.and(PlayerSpecifications.byTeam(parseTeamId(teamId)));
        }

        Pageable pageable = PageRequest.of(page, size);
        return playerRepository.findAll(spec, pageable);
    }

    public Optional<Players> getPlayer(UUID id) {
        if (id == null) return Optional.empty();
        return playerRepository.findById(id);
    }

    @Transactional
    @Override
    public Players createPlayer(PlayerRequestDTO player) {
        if (player.getFirstname() == null || player.getLastname() == null) {
            throw new IllegalArgumentException("Firstname and lastname must not be null");
        }
        String firstname = player.getFirstname().trim();
        String lastname = player.getLastname().trim();
        Players savedPlayer = playerRepository.save(new Players(firstname, lastname));
        List<UUID> teamIds = player.getTeamIds() == null ? Collections.emptyList() : player.getTeamIds();
        teamIds.forEach(teamId -> {
            Optional<Teams> teamsOpt = teamRepository.findById(teamId);
            teamsOpt.ifPresent(team -> {
                PlayerTeam playerTeamNew = new PlayerTeam(savedPlayer, team);
                playerTeamRepository.save(playerTeamNew);
            });
        });
        return savedPlayer;
    }

    @Transactional
    @Override
    public void deletePlayer(UUID id) {
        if (!playerRepository.existsById(id)) {
            throw new PlayerNotFoundException();
        }
        playerTeamRepository.deleteByIdPlayerId(id);
        playerKickerInformationsRepository.deleteById(id);
        playerRepository.deleteById(id);
        try {
            // matches and accounts keep their foreign key: the database refuses, and everything is rolled back
            playerRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new PlayerInUseException(e);
        }
    }

    public List<Players> getUnassociatedPlayers(String sport, String teamId) {
        Specification<Players> spec = (root, query, cb) -> cb.conjunction();

        if (sport != null && !sport.isBlank()) {
            spec = spec.and(PlayerSpecifications.bySport(sport));
        }

        if (isValidUuid(teamId)) {
            spec = spec.and(PlayerSpecifications.byTeam(parseTeamId(teamId)));
        }

        spec = spec.and(PlayerSpecifications.withoutUser());

        return playerRepository.findAll(spec);
    }

    @Transactional
    @Override
    public void updateKickerCurrentElos(Map<UUID, Integer> currentElos, int defaultElo) {
        updateKickerElos(currentElos, defaultElo, PlayerKickerInformations::setPlayerCurrentElo);
    }

    @Transactional
    @Override
    public void updateKickerCurrentSeasonalElos(Map<UUID, Integer> currentSeasonalElos, int defaultElo) {
        updateKickerElos(currentSeasonalElos, defaultElo, PlayerKickerInformations::setPlayerCurrentSeasonalElo);
    }

    private void updateKickerElos(
            Map<UUID, Integer> elos,
            int defaultElo,
            BiConsumer<PlayerKickerInformations, Integer> setElo
    ) {
        Set<UUID> playersWithoutInformations = new HashSet<>(elos.keySet());
        for (PlayerKickerInformations informations : playerKickerInformationsRepository.findAll()) {
            setElo.accept(informations, elos.getOrDefault(informations.getPlayerId(), defaultElo));
            playersWithoutInformations.remove(informations.getPlayerId());
        }
        List<PlayerKickerInformations> createdInformations = playersWithoutInformations.stream()
                .map(playerId -> {
                    PlayerKickerInformations informations =
                            new PlayerKickerInformations(playerRepository.getReferenceById(playerId));
                    // both columns are NOT NULL: the other variant may not have run yet
                    informations.setPlayerCurrentElo(defaultElo);
                    informations.setPlayerCurrentSeasonalElo(defaultElo);
                    setElo.accept(informations, elos.get(playerId));
                    return informations;
                })
                .toList();
        playerKickerInformationsRepository.saveAll(createdInformations);
    }

    // Never echo the rejected value (UUID.fromString puts it in its message).
    private static UUID parseTeamId(String teamId) {
        try {
            return UUID.fromString(teamId);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid value for parameter 'teamId'");
        }
    }

    private boolean isValidUuid(String id) {
        return id != null && !id.isBlank()
                && !"undefined".equalsIgnoreCase(id)
                && !"null".equalsIgnoreCase(id);
    }
}
