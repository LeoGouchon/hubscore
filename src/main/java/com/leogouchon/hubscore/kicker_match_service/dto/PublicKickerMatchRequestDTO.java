package com.leogouchon.hubscore.kicker_match_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PublicKickerMatchRequestDTO {
    @NotBlank
    @Size(max = 64)
    private String code;

    @Valid
    @NotNull
    private KickerMatchRequestDTO match;
}
