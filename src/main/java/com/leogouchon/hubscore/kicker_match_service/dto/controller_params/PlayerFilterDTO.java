package com.leogouchon.hubscore.kicker_match_service.dto.controller_params;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class PlayerFilterDTO {
    private LogicalOperator operator;

    @Size(max = 10)
    private List<@Valid PlayerGroupDTO> groups;

    public boolean isPlayerFilterConform() {
        if (groups == null) return false;
        return groups.stream().allMatch(PlayerGroupDTO::isPlayerGroupConform) && operator != null;
    }
}
