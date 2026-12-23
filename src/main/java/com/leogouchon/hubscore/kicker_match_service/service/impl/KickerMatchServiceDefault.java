package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO.EloBeforeMatchContext;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO.KickerMatchMetrics;
import com.leogouchon.hubscore.kicker_match_service.dto.controller_params.PlayerFilterDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerElo;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerEloSeasonal;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEvent;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatches;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchAccessCode;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerEloSeasonalRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerLiveMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchWinChanceRepository;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.EloVisibilityProjection;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchAccessCodeService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchService;
import com.leogouchon.hubscore.kicker_match_service.service.LiveMatchTimeline;
import com.leogouchon.hubscore.kicker_match_service.specification.KickerMatchSpecifications;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.user_service.entity.Users;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.leogouchon.hubscore.kicker_match_service.service.KickerEloVisibilityRules.MIN_RANKED_MATCHES;

@Service
public class KickerMatchServiceDefault implements KickerMatchService {
    private final KickerMatchRepository matchRepository;
    private final KickerEloRepository kickerEloRepository;
    private final KickerEloSeasonalRepository kickerEloSeasonalRepository;
    private final PlayerService playerService;
    private final KickerMatchWinChanceRepository winChanceRepository;
    private final KickerMatchAccessCodeService accessCodeService;
    private final KickerEloRecalculationService eloRecalculationService;
    private final KickerLiveMatchRepository liveMatchRepository;

    public KickerMatchServiceDefault(
            KickerMatchRepository matchRepository,
            KickerEloRepository kickerEloRepository,
            KickerEloSeasonalRepository kickerEloSeasonalRepository,
            PlayerService playerService,
            KickerMatchWinChanceRepository winChanceRepository,
            KickerMatchAccessCodeService accessCodeService,
            KickerEloRecalculationService eloRecalculationService,
            KickerLiveMatchRepository liveMatchRepository) {
        this.matchRepository = matchRepository;
        this.kickerEloRepository = kickerEloRepository;
        this.kickerEloSeasonalRepository = kickerEloSeasonalRepository;
        this.playerService = playerService;
        this.winChanceRepository = winChanceRepository;
        this.accessCodeService = accessCodeService;
        this.eloRecalculationService = eloRecalculationService;
        this.liveMatchRepository = liveMatchRepository;
    }

    @Transactional
    @Override
    public KickerMatches createMatch(UUID player1TeamAId, UUID player2TeamAId,
                                     UUID player1TeamBId, UUID player2TeamBId,
                                     Integer finalScoreA, Integer finalScoreB,
                                     Users createdByUser) {
        MatchPlayers players = resolvePlayers(player1TeamAId, player2TeamAId, player1TeamBId, player2TeamBId);

        // Lock before the match takes its date: a concurrent creation commits first and gets an earlier date, so the win
        // chance computed below sees every earlier match. Taken after the INSERT, two concurrent creations would deadlock.
        matchRepository.lockForEloRecalculation();
        KickerMatches match = saveMatch(players, finalScoreA, finalScoreB, createdByUser);
        eloRecalculationService.handleMatchCreated(match);

        return match;
    }

    @Transactional
    @Override
    public KickerMatches createLiveMatch(KickerMatchRequestDTO matchRequest, Users createdByUser) {
        requireKnownPlayers(matchRequest);
        MatchPlayers players = resolvePlayers(matchRequest.player1AId(), matchRequest.player2AId(),
                matchRequest.player1BId(), matchRequest.player2BId());
        List<KickerLiveMatchEvent> events = LiveMatchTimeline.resolveEvents(matchRequest);

        // lock before the match takes its date, as in createMatch
        matchRepository.lockForEloRecalculation();
        KickerLiveMatchRequestDTO live = matchRequest.live();
        // looked up under the lock: the same match sent at the same time is then already committed, so it is found here
        if (liveMatchRepository.existsBySubmissionId(live.id())) {
            throw new KickerLiveMatchAlreadyExistsException("Live match already recorded");
        }
        KickerMatches match = saveMatch(players, matchRequest.scoreA(), matchRequest.scoreB(), createdByUser);
        liveMatchRepository.save(new KickerLiveMatches(
                match, live.id(), live.startingAttackerAId(), live.startingAttackerBId(), events));
        eloRecalculationService.handleMatchCreated(match);

        return match;
    }

    @Transactional
    @Override
    public KickerMatches createMatchWithCode(String code, KickerMatchRequestDTO matchRequest) {
        KickerMatchAccessCode accessCode = accessCodeService.getActiveCodeForUse(code);

        KickerMatches match = createMatch(
                matchRequest.player1AId(),
                matchRequest.player2AId(),
                matchRequest.player1BId(),
                matchRequest.player2BId(),
                matchRequest.scoreA(),
                matchRequest.scoreB(),
                null
        );

        accessCodeService.markCodeUsed(accessCode, match.getCreatedAt());
        return match;
    }

    @Transactional
    @Override
    public void deleteMatch(UUID id) {
        // lock before reading the match: a concurrent deletion of the same match commits first, so this one gets a 404
        // instead of a failed DELETE; taken after the DELETE, two concurrent deletions would deadlock
        matchRepository.lockForEloRecalculation();
        KickerMatches match = matchRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("match not found: " + id));

        matchRepository.delete(match);
        // send the pending delete to the database so the recalculation does not read the deleted match
        matchRepository.flush();

        eloRecalculationService.recalculateElo();
    }

    public void recalculateElo() {
        eloRecalculationService.recalculateElo();
    }


    public Page<KickerMatchResponseDTO> getMatches(int page, int size, List<UUID> playerIds, PlayerFilterDTO playerFilterDTO, Long date, String dateOrder) {
        Specification<KickerMatches> filter = KickerMatchSpecifications.withFilters(playerIds, playerFilterDTO, date);

        // id breaks ties between matches recorded at the same instant: no match on two pages, none skipped.
        Sort sort = Sort.by("createdAt", "id");

        sort = "descend".equalsIgnoreCase(dateOrder)
                ? sort.descending()
                : sort.ascending();

        Pageable pageable = PageRequest.of(page, size, sort);

        Page<KickerMatches> matchesPage = matchRepository.findAll(filter, pageable);
        List<UUID> matchIds = matchesPage.getContent().stream()
                .map(KickerMatches::getId)
                .toList();

        if (matchIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, matchesPage.getTotalElements());
        }

        List<KickerElo> elos = kickerEloRepository.findAllByMatchIdIn(matchIds);
        List<KickerEloSeasonal> seasonalElos = kickerEloSeasonalRepository.findAllByMatchIdIn(matchIds);
        Map<UUID, Set<UUID>> visibleGlobalEloBeforeMatch = groupVisiblePairs(
                kickerEloRepository.findVisibleEloBeforeMatchPairs(matchIds, MIN_RANKED_MATCHES)
        );
        Map<UUID, Set<UUID>> visibleSeasonalEloBeforeMatch = groupVisiblePairs(
                kickerEloSeasonalRepository.findVisibleSeasonalEloBeforeMatchPairs(matchIds, MIN_RANKED_MATCHES)
        );
        Map<UUID, Double> winChanceTeamAByMatchId = winChanceRepository.findAllById(matchIds).stream()
                .collect(Collectors.toMap(KickerMatchWinChances::getMatchId, KickerMatchWinChances::getWinChanceTeamA));

        Map<UUID, KickerElo> eloMap = elos.stream()
                .collect(Collectors.toMap(e -> e.getMatch().getId(), e -> e, (existing, duplicate) -> existing));
        Map<UUID, KickerEloSeasonal> eloSeasonalMap = seasonalElos.stream()
                .collect(Collectors.toMap(e -> e.getMatch().getId(), e -> e, (existing, duplicate) -> existing));
        Map<UUID, Map<UUID, Integer>> eloChangeByMatchId = elos.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getMatch().getId(),
                        Collectors.toMap(e -> e.getPlayer().getId(), KickerElo::getEloChange)
                ));
        Map<UUID, Map<UUID, Integer>> visibleGlobalEloBeforeMatchByMatchId = elos.stream()
                .filter(e -> isVisible(visibleGlobalEloBeforeMatch, e.getMatch().getId(), e.getPlayer().getId()))
                .collect(Collectors.groupingBy(
                        e -> e.getMatch().getId(),
                        Collectors.toMap(e -> e.getPlayer().getId(), KickerElo::getEloBeforeMatch)
                ));
        Map<UUID, Map<UUID, Integer>> visibleSeasonalEloBeforeMatchByMatchId = seasonalElos.stream()
                .filter(e -> isVisible(visibleSeasonalEloBeforeMatch, e.getMatch().getId(), e.getPlayer().getId()))
                .collect(Collectors.groupingBy(
                        e -> e.getMatch().getId(),
                        Collectors.toMap(e -> e.getPlayer().getId(), KickerEloSeasonal::getEloBeforeMatch)
                ));

        List<KickerMatchResponseDTO> dtoList = matchesPage.getContent().stream()
                .map(m -> {
                    int eloChange = Optional.ofNullable(eloMap.get(m.getId()))
                            .map(match -> Math.abs(match.getEloChange()))
                            .orElse(0);
                    int eloSeasonalChange = Optional.ofNullable(eloSeasonalMap.get(m.getId()))
                            .map(match -> Math.abs(match.getEloChange()))
                            .orElse(0);
                    Map<UUID, Integer> eloChangeByPlayerId = eloChangeByMatchId.getOrDefault(m.getId(), Map.of());
                    Map<UUID, Integer> globalEloBeforeMatchByPlayerId = visibleGlobalEloBeforeMatchByMatchId.getOrDefault(m.getId(), Map.of());
                    Map<UUID, Integer> seasonalEloBeforeMatchByPlayerId = visibleSeasonalEloBeforeMatchByMatchId.getOrDefault(m.getId(), Map.of());
                    EloBeforeMatchContext eloBeforeMatchContext = new EloBeforeMatchContext(
                            globalEloBeforeMatchByPlayerId,
                            seasonalEloBeforeMatchByPlayerId
                    );
                    Double winChanceTeamA = winChanceTeamAByMatchId.get(m.getId());
                    KickerMatchMetrics metrics = new KickerMatchMetrics(
                            eloChange,
                            eloSeasonalChange,
                            getTeamEloChange(m.getPlayer1A(), eloChangeByPlayerId),
                            getTeamEloChange(m.getPlayer1B(), eloChangeByPlayerId),
                            winChanceTeamA,
                            getWinChanceTeamB(winChanceTeamA)
                    );
                    return new KickerMatchResponseDTO(
                            m,
                            metrics,
                            eloBeforeMatchContext
                    );
                })
                .toList();

        return new PageImpl<>(dtoList, pageable, matchesPage.getTotalElements());
    }

    public Optional<KickerMatches> getMatch(UUID id) {
        return matchRepository.findById(id);
    }

    public Optional<KickerMatchResponseDTO> getMatchResponseDTO(UUID id) {
        return matchRepository.findById(id).map(m -> {
            List<KickerElo> elos = kickerEloRepository.findAllByMatchIdIn(List.of(m.getId()));
            List<KickerEloSeasonal> seasonalElos = kickerEloSeasonalRepository.findAllByMatchIdIn(List.of(m.getId()));
            Map<UUID, Set<UUID>> visibleGlobalEloBeforeMatch = groupVisiblePairs(
                    kickerEloRepository.findVisibleEloBeforeMatchPairs(List.of(m.getId()), MIN_RANKED_MATCHES)
            );
            Map<UUID, Set<UUID>> visibleSeasonalEloBeforeMatch = groupVisiblePairs(
                    kickerEloSeasonalRepository.findVisibleSeasonalEloBeforeMatchPairs(List.of(m.getId()), MIN_RANKED_MATCHES)
            );

            KickerElo elo = elos.stream().findFirst().orElse(null);
            KickerEloSeasonal eloSeasonal = seasonalElos.stream().findFirst().orElse(null);
            Map<UUID, Integer> globalEloBeforeMatchByPlayerId = elos.stream()
                    .filter(e -> isVisible(visibleGlobalEloBeforeMatch, e.getMatch().getId(), e.getPlayer().getId()))
                    .collect(Collectors.toMap(e -> e.getPlayer().getId(), KickerElo::getEloBeforeMatch));
            Map<UUID, Integer> seasonalEloBeforeMatchByPlayerId = seasonalElos.stream()
                    .filter(e -> isVisible(visibleSeasonalEloBeforeMatch, e.getMatch().getId(), e.getPlayer().getId()))
                    .collect(Collectors.toMap(e -> e.getPlayer().getId(), KickerEloSeasonal::getEloBeforeMatch));
            Map<UUID, Integer> eloChangeByPlayerId = elos.stream()
                    .collect(Collectors.toMap(e -> e.getPlayer().getId(), KickerElo::getEloChange));
            EloBeforeMatchContext eloBeforeMatchContext = new EloBeforeMatchContext(
                    globalEloBeforeMatchByPlayerId,
                    seasonalEloBeforeMatchByPlayerId
            );

            int eloChange = Optional.ofNullable(elo)
                    .map(e -> Math.abs(e.getEloChange()))
                    .orElse(0);

            int eloSeasonalChange = Optional.ofNullable(eloSeasonal)
                    .map(e -> Math.abs(e.getEloChange()))
                    .orElse(0);
            Double winChanceTeamA = winChanceRepository.findById(m.getId())
                    .map(KickerMatchWinChances::getWinChanceTeamA)
                    .orElse(null);
            KickerMatchMetrics metrics = new KickerMatchMetrics(
                    eloChange,
                    eloSeasonalChange,
                    getTeamEloChange(m.getPlayer1A(), eloChangeByPlayerId),
                    getTeamEloChange(m.getPlayer1B(), eloChangeByPlayerId),
                    winChanceTeamA,
                    getWinChanceTeamB(winChanceTeamA)
            );

            return new KickerMatchResponseDTO(
                    m,
                    metrics,
                    eloBeforeMatchContext
            );
        });
    }

    // resolvePlayers takes an unknown second player for a missing one: two of them would turn a 2v2 into a 1v1
    private void requireKnownPlayers(KickerMatchRequestDTO matchRequest) {
        boolean allKnown = Stream.of(matchRequest.player1AId(), matchRequest.player2AId(),
                        matchRequest.player1BId(), matchRequest.player2BId())
                .filter(Objects::nonNull)
                .allMatch(playerId -> playerService.getPlayer(playerId).isPresent());
        if (!allKnown) {
            throw new IllegalArgumentException("Unknown player");
        }
    }

    private MatchPlayers resolvePlayers(UUID player1AId, UUID player2AId, UUID player1BId, UUID player2BId) {
        Optional<Players> playerA1 = playerService.getPlayer(player1AId);
        Optional<Players> playerA2 = playerService.getPlayer(player2AId);
        Optional<Players> playerB1 = playerService.getPlayer(player1BId);
        Optional<Players> playerB2 = playerService.getPlayer(player2BId);

        if (playerA1.isEmpty() || playerB1.isEmpty()) {
            throw new IllegalArgumentException("Player 1 from each team is required");
        }

        boolean is1v1 = playerA2.isEmpty() && playerB2.isEmpty();
        boolean is2v2 = playerA2.isPresent() && playerB2.isPresent();

        if (!is1v1 && !is2v2) {
            throw new IllegalArgumentException("Must have exactly two or four players (1v1 or 2v2)");
        }

        Set<Players> players = new HashSet<>();
        players.add(playerA1.get());
        players.add(playerB1.get());
        playerA2.ifPresent(players::add);
        playerB2.ifPresent(players::add);

        if (!(players.size() == 2 || players.size() == 4)) {
            throw new IllegalArgumentException("Players must be unique (2 or 4 distinct players)");
        }

        return new MatchPlayers(playerA1.get(), playerA2.orElse(null), playerB1.get(), playerB2.orElse(null));
    }

    private KickerMatches saveMatch(MatchPlayers players, Integer scoreA, Integer scoreB, Users createdByUser) {
        KickerMatches match = new KickerMatches(players.player1A(), players.player2A(), players.player1B(),
                players.player2B(), scoreA, scoreB, createdByUser);
        matchRepository.save(match);
        return match;
    }

    private Integer getTeamEloChange(Players player, Map<UUID, Integer> eloChangeByPlayerId) {
        return eloChangeByPlayerId.get(player.getId());
    }

    private Map<UUID, Set<UUID>> groupVisiblePairs(List<EloVisibilityProjection> visiblePairs) {
        return visiblePairs.stream()
                .collect(Collectors.groupingBy(
                        EloVisibilityProjection::getMatchId,
                        Collectors.mapping(EloVisibilityProjection::getPlayerId, Collectors.toSet())
                ));
    }

    private boolean isVisible(Map<UUID, Set<UUID>> visiblePairs, UUID matchId, UUID playerId) {
        return visiblePairs.getOrDefault(matchId, Set.of()).contains(playerId);
    }

    private Double getWinChanceTeamB(Double winChanceTeamA) {
        if (winChanceTeamA == null) {
            return null;
        }

        return 1.0 - winChanceTeamA;
    }

    private record MatchPlayers(Players player1A, Players player2A, Players player1B, Players player2B) {
    }
}
