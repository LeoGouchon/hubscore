package com.leogouchon.hubscore.testutil;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.PublicKickerMatchRequestDTO;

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
        return new KickerMatchRequestDTO(player1A, player2A, player1B, player2B, scoreA, scoreB);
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
}
