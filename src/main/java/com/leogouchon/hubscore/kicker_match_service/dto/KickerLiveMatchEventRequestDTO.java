package com.leogouchon.hubscore.kicker_match_service.dto;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatchEventType;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "One action of a live match, in the order of play")
public record KickerLiveMatchEventRequestDTO(
        @NotNull
        @Schema(description = "Goal, own goal or swap of the positions of a team")
        KickerLiveMatchEventType type,
        @NotNull
        @Schema(description = "Team that gets the goal, or that swaps its positions")
        KickerTeam team,
        @Schema(description = "GOAL: scorer, null if unknown. OWN_GOAL: player of the opposing team, required. "
                + "POSITION_SWAP: always null")
        UUID playerId,
        @NotNull
        @Min(0)
        @Max(7_200_000)
        @Schema(description = "Time since the kick-off, in milliseconds (2 hours at most)", example = "12400")
        Integer elapsedMs
) {
}
