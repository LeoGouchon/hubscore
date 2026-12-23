package com.leogouchon.hubscore.kicker_match_service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;

import java.util.UUID;

@Schema(description = "Data Transfer Object for creating a match")
public record KickerMatchRequestDTO(
        @NotNull
        @Schema(description = "ID of first player of team A")
        UUID player1AId,
        @Schema(description = "ID of second player of team A (can be null)")
        UUID player2AId,
        @NotNull
        @Schema(description = "ID of first player of team B")
        UUID player1BId,
        @Schema(description = "ID of second player of team B (can be null)")
        UUID player2BId,
        @NotNull
        @Schema(description = "Final score of team A", example = "10")
        Integer scoreA,
        @NotNull
        @Schema(description = "Final score of team B", example = "7")
        Integer scoreB,
        @Valid
        @Null(groups = AccessCodeCreation.class, message = "A live match cannot be recorded with an access code")
        @Schema(description = "Events of the match if it was recorded live (can be null)")
        KickerLiveMatchRequestDTO live
) {
}
