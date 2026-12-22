package com.leogouchon.hubscore.kicker_match_service.controller;

import com.leogouchon.hubscore.common.dto.ApiErrorResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/kicker/players")
@Tag(name = "Kicker")
@Tag(name = "Achievements")
public class KickerAchievementController {
    private final KickerAchievementService achievementService;

    public KickerAchievementController(KickerAchievementService achievementService) {
        this.achievementService = achievementService;
    }

    @Operation(
            summary = "Get the achievements of a player",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Every achievement of the catalogue, in catalogue order",
                            content = @Content(array = @ArraySchema(
                                    schema = @Schema(implementation = KickerAchievementResponseDTO.class)))
                    ),
                    @ApiResponse(
                            responseCode = "400",
                            description = "Malformed player id",
                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class))
                    ),
                    @ApiResponse(
                            responseCode = "404",
                            description = "Player not found",
                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDTO.class))
                    )
            }
    )
    @SecurityRequirements()
    @GetMapping("/{playerId}/achievements")
    public ResponseEntity<List<KickerAchievementResponseDTO>> getPlayerAchievements(@PathVariable UUID playerId) {
        return ResponseEntity.ok(achievementService.getPlayerAchievements(playerId));
    }
}
