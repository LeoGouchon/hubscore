package com.leogouchon.hubscore.kicker_match_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * One action of a live match. The team is the one that gets the goal, or that swaps its positions.
 */
@Getter
@Embeddable
public class KickerLiveMatchEvent {
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", length = 16, nullable = false)
    private KickerLiveMatchEventType type;

    // Hibernate maps an enum of length 1 to CHAR, which fails the validation of the VARCHAR column at startup
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "team", length = 1, nullable = false)
    private KickerTeam team;

    @Column(name = "player_id")
    private UUID playerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "player_position", length = 16)
    private KickerPosition position;

    @Column(name = "elapsed_ms", nullable = false)
    private int elapsedMs;

    protected KickerLiveMatchEvent() {
    }

    public KickerLiveMatchEvent(KickerLiveMatchEventType type, KickerTeam team, UUID playerId,
                                KickerPosition position, int elapsedMs) {
        this.type = type;
        this.team = team;
        this.playerId = playerId;
        this.position = position;
        this.elapsedMs = elapsedMs;
    }
}
