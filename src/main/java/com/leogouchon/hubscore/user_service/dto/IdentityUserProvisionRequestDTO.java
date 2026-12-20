package com.leogouchon.hubscore.user_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record IdentityUserProvisionRequestDTO(
        @NotNull UUID identityUserId,
        @NotBlank @Email @Size(max = 255) String email,
        @Size(max = 255) String firstName,
        @Size(max = 255) String lastName,
        UUID playerId) {
}
