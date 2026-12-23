package com.leogouchon.hubscore.kicker_match_service.service;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchEventRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEvent;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerPosition;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rules of a live match: replays its events in order, checks them and deduces the position of each player.
 */
public final class LiveMatchTimeline {
    private static final int GOALS_TO_WIN = 10;

    private final KickerMatchRequestDTO matchRequest;
    private final boolean doubles;
    private final Map<KickerTeam, Integer> goals = new EnumMap<>(Map.of(KickerTeam.A, 0, KickerTeam.B, 0));
    private final Map<KickerTeam, UUID> attackers = new EnumMap<>(KickerTeam.class);
    private int lastElapsedMs;

    private LiveMatchTimeline(KickerMatchRequestDTO matchRequest) {
        this.matchRequest = matchRequest;
        this.doubles = matchRequest.player2AId() != null;
    }

    /**
     * Checks the events of a match and resolves the position of the player of each one. The match must have a live part
     * and 2 or 4 known, distinct players.
     *
     * @throws IllegalArgumentException on the first broken rule, with a message written for the client
     */
    public static List<KickerLiveMatchEvent> resolveEvents(KickerMatchRequestDTO matchRequest) {
        LiveMatchTimeline timeline = new LiveMatchTimeline(matchRequest);
        timeline.placeStartingAttackers(matchRequest.live());
        List<KickerLiveMatchEvent> events = new ArrayList<>();
        for (KickerLiveMatchEventRequestDTO event : matchRequest.live().events()) {
            events.add(timeline.play(event));
        }
        timeline.checkFinalScore();
        return events;
    }

    private void placeStartingAttackers(KickerLiveMatchRequestDTO live) {
        UUID attackerA = live.startingAttackerAId();
        UUID attackerB = live.startingAttackerBId();
        if (!doubles) {
            require(attackerA == null && attackerB == null, "A 1v1 live match has no starting attacker");
            return;
        }
        require(attackerA != null && attackerB != null,
                "A 2v2 live match needs a starting attacker in each team");
        require(playsIn(KickerTeam.A, attackerA) && playsIn(KickerTeam.B, attackerB),
                "A starting attacker must play in their team");
        attackers.put(KickerTeam.A, attackerA);
        attackers.put(KickerTeam.B, attackerB);
    }

    private KickerLiveMatchEvent play(KickerLiveMatchEventRequestDTO event) {
        require(!isWon(), "No event is allowed after the tenth goal of a team");
        require(event.elapsedMs() >= lastElapsedMs, "Event times must not decrease");
        lastElapsedMs = event.elapsedMs();

        KickerTeam team = event.team();
        UUID playerId = event.playerId();
        KickerPosition position = switch (event.type()) {
            case GOAL -> {
                require(playerId == null || playsIn(team, playerId),
                        "A scorer must play in the team that gets the goal");
                goals.merge(team, 1, Integer::sum);
                yield positionOf(team, playerId);
            }
            case OWN_GOAL -> {
                require(playerId != null && playsIn(team.opponent(), playerId),
                        "An own goal needs a player of the opposing team");
                goals.merge(team, 1, Integer::sum);
                yield positionOf(team.opponent(), playerId);
            }
            case POSITION_SWAP -> {
                require(doubles, "A 1v1 live match has no position swap");
                require(playerId == null, "A position swap must not name a player");
                attackers.compute(team, (key, attacker) -> teammateOf(team, attacker));
                yield null;
            }
        };
        return new KickerLiveMatchEvent(event.type(), team, playerId, position, event.elapsedMs());
    }

    private void checkFinalScore() {
        require(isWon(), "The last event must be the tenth goal of a team");
        require(goals.get(KickerTeam.A).equals(matchRequest.scoreA())
                && goals.get(KickerTeam.B).equals(matchRequest.scoreB()), "The score does not match the events");
    }

    private boolean isWon() {
        return goals.containsValue(GOALS_TO_WIN);
    }

    private KickerPosition positionOf(KickerTeam team, UUID playerId) {
        if (!doubles || playerId == null) {
            return null;
        }
        return playerId.equals(attackers.get(team)) ? KickerPosition.ATTACKER : KickerPosition.DEFENDER;
    }

    private boolean playsIn(KickerTeam team, UUID playerId) {
        return playerId.equals(firstPlayerOf(team)) || playerId.equals(secondPlayerOf(team));
    }

    private UUID teammateOf(KickerTeam team, UUID playerId) {
        return playerId.equals(firstPlayerOf(team)) ? secondPlayerOf(team) : firstPlayerOf(team);
    }

    private UUID firstPlayerOf(KickerTeam team) {
        return team == KickerTeam.A ? matchRequest.player1AId() : matchRequest.player1BId();
    }

    private UUID secondPlayerOf(KickerTeam team) {
        return team == KickerTeam.A ? matchRequest.player2AId() : matchRequest.player2BId();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
