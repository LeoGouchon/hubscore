package com.leogouchon.hubscore.kicker_match_service.controller;


import com.leogouchon.hubscore.common.dto.PaginatedResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.PublicKickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.controller_params.PlayerFilterDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchService;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/v1/kicker/matches")
@Tag(name = "Kicker")
@Tag(name = "Match")
public class KickerMatchController {

    private final KickerMatchService matchService;
    private final UserService userService;

    @Autowired
    public KickerMatchController(
            KickerMatchService matchService,
            UserService userService
    ) {
        this.matchService = matchService;
        this.userService = userService;
    }

    @Operation(
            summary = "Return matches",
            description = "Return matches from the database",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Matches found"),
            }
    )
    @GetMapping
    public ResponseEntity<PaginatedResponseDTO<KickerMatchResponseDTO>> getMatches(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
            @RequestParam(name = "playerIds", required = false) @Size(max = 20) List<UUID> playerIds,
            @Parameter(
                    description = "Advanced filter. Example: filter.operator=AND&filter.groups[0].operator=WITH&filter.groups[0].playerIds[0]={uuid}&filter.groups[0].playerIds[1]={uuid}"
            )
            @Valid @ModelAttribute("filter") PlayerFilterDTO filter,
            @RequestParam(name = "date", required = false) Long date,
            @RequestParam(name = "dateOrder", required = false, defaultValue = "ascend") String dateOrder
    ) {
        Page<KickerMatchResponseDTO> matchesPage = matchService.getMatches(page, size, playerIds, filter, date, dateOrder);
        PaginatedResponseDTO<KickerMatchResponseDTO> response = new PaginatedResponseDTO<>(
                matchesPage.getContent(),
                matchesPage.getNumber(),
                matchesPage.getTotalPages(),
                matchesPage.getTotalElements(),
                matchesPage.getSize()
        );
        return ResponseEntity.ok(response);
    }

    @ApiResponse(responseCode = "200", description = "Match with given id found")
    @ApiResponse(responseCode = "404", description = "Match not found", content = {@Content(schema = @Schema())})
    @GetMapping("/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}")
    public ResponseEntity<KickerMatchResponseDTO> getMatch(@PathVariable UUID id) {
        KickerMatchResponseDTO match = matchService.getMatchResponseDTO(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
        return ResponseEntity.ok(match);
    }

    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "Create match",
            description = "Create a new match, with its events if it was recorded live",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Match created"),
                    @ApiResponse(responseCode = "400", description = "Bad request", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "409", description = "Live match already recorded", content = {@Content(schema = @Schema())})
            }
    )
    @PostMapping
    public ResponseEntity<KickerMatchResponseDTO> createMatch(@Valid @RequestBody KickerMatchRequestDTO matchRequest, @AuthenticationPrincipal Jwt jwt) {
        // a valid token without a hubscore account still creates the match, without creator
        Users createdByUser = userService.findByIdentityUserId(UUID.fromString(jwt.getSubject())).orElse(null);
        KickerMatches createdMatch = matchRequest.live() != null
                ? matchService.createLiveMatch(matchRequest, createdByUser)
                : matchService.createMatch(
                        matchRequest.player1AId(),
                        matchRequest.player2AId(),
                        matchRequest.player1BId(),
                        matchRequest.player2BId(),
                        matchRequest.scoreA(),
                        matchRequest.scoreB(),
                        createdByUser
                );
        URI location = URI.create("/api/v1/kicker/matches/" + createdMatch.getId());
        KickerMatchResponseDTO match = matchService.getMatchResponseDTO(createdMatch.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to load created match"));
        return ResponseEntity.created(location).body(match);
    }

    @Operation(
            summary = "Create match with access code",
            description = "Create a new match without an account by consuming an active access code",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Match created"),
                    @ApiResponse(responseCode = "400", description = "Bad request", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "401", description = "Invalid or inactive access code", content = {@Content(schema = @Schema())})
            }
    )
    @PostMapping("/public")
    public ResponseEntity<KickerMatchResponseDTO> createMatchWithCode(@Valid @RequestBody PublicKickerMatchRequestDTO request) {
        KickerMatches createdMatch = matchService.createMatchWithCode(request.code(), request.match());
        URI location = URI.create("/api/v1/kicker/matches/" + createdMatch.getId());
        KickerMatchResponseDTO match = matchService.getMatchResponseDTO(createdMatch.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to load created match"));
        return ResponseEntity.created(location).body(match);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN')")
    @ApiResponse(responseCode = "204", description = "Match deleted successfully")
    @ApiResponse(responseCode = "404", description = "Match to delete not found", content = {@Content(schema = @Schema())})
    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())})
    @DeleteMapping("/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}")
    public ResponseEntity<Void> deleteMatch(@PathVariable UUID id) {
        matchService.deleteMatch(id);
        return ResponseEntity.noContent().build();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/recalculate-elo")
    public ResponseEntity<?> recalculateElo() {
        matchService.recalculateElo();
        return ResponseEntity.ok("ELO recalculated for all matches");
    }
}

