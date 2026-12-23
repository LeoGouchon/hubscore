package com.leogouchon.hubscore.kicker_match_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PublicKickerMatchRequestDTO(
        @NotBlank
        @Size(max = 64)
        String code,

        @Valid
        @NotNull
        KickerMatchRequestDTO match
) {
}
