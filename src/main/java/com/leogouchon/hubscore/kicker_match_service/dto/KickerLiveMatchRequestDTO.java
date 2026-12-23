package com.leogouchon.hubscore.kicker_match_service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

@Schema(description = "How a match recorded live went")
public record KickerLiveMatchRequestDTO(
        @NotNull
        @Schema(description = "ID created by the client at the kick-off: a match already recorded with it is refused")
        UUID id,
        @Schema(description = "Starting attacker of team A (required in 2v2, null in 1v1)")
        UUID startingAttackerAId,
        @Schema(description = "Starting attacker of team B (required in 2v2, null in 1v1)")
        UUID startingAttackerBId,
        @NotEmpty
        @Size(max = 50)
        @Schema(description = "Events in the order of play, the last one being the tenth goal of a team")
        List<@NotNull @Valid KickerLiveMatchEventRequestDTO> events
) {
}
