package com.leogouchon.hubscore.kicker_match_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.UUID;

/**
 * Win chance of team A before a match, derived from the earlier matches; team B's chance is its complement.
 */
@Getter
@Entity
@Table(name = "kicker_match_win_chances")
public class KickerMatchWinChances {
    @Id
    @Column(name = "match_id", updatable = false, nullable = false)
    private UUID matchId;

    @Column(name = "win_chance_team_a", nullable = false)
    private double winChanceTeamA;

    protected KickerMatchWinChances() {
    }

    public KickerMatchWinChances(UUID matchId, double winChanceTeamA) {
        this.matchId = matchId;
        this.winChanceTeamA = winChanceTeamA;
    }
}
