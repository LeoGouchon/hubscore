package com.leogouchon.hubscore.kicker_match_service.controller;

import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchAccessCodeCreateRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchAccessCodeResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchAccessCodeService;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/v1/admin/kicker-match-codes")
@Tag(name = "Kicker Match Access Codes")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasRole('ADMIN')")
public class KickerMatchAccessCodeController {
    private final KickerMatchAccessCodeService accessCodeService;
    private final UserService userService;

    public KickerMatchAccessCodeController(KickerMatchAccessCodeService accessCodeService, UserService userService) {
        this.accessCodeService = accessCodeService;
        this.userService = userService;
    }

    // No Location header: there is no endpoint to read a single access code.
    @Operation(
            summary = "Create an access code",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Access code created"),
                    @ApiResponse(responseCode = "400", description = "Invalid request", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "401", description = "Unauthorized", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "403", description = "Forbidden", content = {@Content(schema = @Schema())}),
                    @ApiResponse(responseCode = "409", description = "Access code already exists", content = {@Content(schema = @Schema())})
            }
    )
    @PostMapping
    public ResponseEntity<KickerMatchAccessCodeResponseDTO> createCode(
            @Valid @RequestBody KickerMatchAccessCodeCreateRequestDTO request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        // the ADMIN role comes from the hubscore account, so a token without account should not reach this point
        Users createdBy = userService.findByIdentityUserId(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new AccessDeniedException("No hubscore account"));
        int length = request.getLength() == null ? 8 : request.getLength();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accessCodeService.createCode(request.getCode(), length, request.getExpiresAt(), createdBy));
    }

    @GetMapping
    public ResponseEntity<List<KickerMatchAccessCodeResponseDTO>> getCodes() {
        return ResponseEntity.ok(accessCodeService.getCodes());
    }

    @PatchMapping("/{id}/revoke")
    public ResponseEntity<KickerMatchAccessCodeResponseDTO> revokeCode(@PathVariable UUID id) {
        return ResponseEntity.ok(accessCodeService.revokeCode(id));
    }
}
