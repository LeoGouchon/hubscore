package com.leogouchon.hubscore.testutil;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchEventRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.PublicKickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEventType;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam;

import java.util.List;
import java.util.UUID;

public final class TestKickerMatchRequests {
    private TestKickerMatchRequests() {
    }

    public static KickerMatchRequestDTO request(
            UUID player1A,
            UUID player2A,
            UUID player1B,
            UUID player2B,
            Integer scoreA,
            Integer scoreB
    ) {
        return new KickerMatchRequestDTO(player1A, player2A, player1B, player2B, scoreA, scoreB, null);
    }

    public static KickerMatchRequestDTO singlesRequest(UUID playerAId, UUID playerBId, int scoreA, int scoreB) {
        return request(playerAId, null, playerBId, null, scoreA, scoreB);
    }

    public static PublicKickerMatchRequestDTO publicSinglesRequest(
            String code,
            UUID playerAId,
            UUID playerBId,
            int scoreA,
            int scoreB
    ) {
        return new PublicKickerMatchRequestDTO(code, singlesRequest(playerAId, playerBId, scoreA, scoreB));
    }

    /**
     * Adds a live part to a match request.
     */
    public static KickerMatchRequestDTO liveRequest(
            KickerMatchRequestDTO match,
            UUID liveId,
            UUID attackerA,
            UUID attackerB,
            List<KickerLiveMatchEventRequestDTO> events
    ) {
        return new KickerMatchRequestDTO(match.player1AId(), match.player2AId(), match.player1BId(),
                match.player2BId(), match.scoreA(), match.scoreB(),
                new KickerLiveMatchRequestDTO(liveId, attackerA, attackerB, events));
    }

    public static KickerLiveMatchEventRequestDTO goal(KickerTeam team, UUID playerId, int elapsedMs) {
        return new KickerLiveMatchEventRequestDTO(KickerLiveMatchEventType.GOAL, team, playerId, elapsedMs);
    }

    public static KickerLiveMatchEventRequestDTO ownGoal(KickerTeam team, UUID playerId, int elapsedMs) {
        return new KickerLiveMatchEventRequestDTO(KickerLiveMatchEventType.OWN_GOAL, team, playerId, elapsedMs);
    }

    public static KickerLiveMatchEventRequestDTO swap(KickerTeam team, int elapsedMs) {
        return new KickerLiveMatchEventRequestDTO(KickerLiveMatchEventType.POSITION_SWAP, team, null, elapsedMs);
    }
}
