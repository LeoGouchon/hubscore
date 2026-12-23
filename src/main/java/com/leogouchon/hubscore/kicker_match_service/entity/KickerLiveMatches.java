package com.leogouchon.hubscore.kicker_match_service.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * How a match recorded live went: the starting attackers (none in 1v1) and every event, in order.
 */
@Getter
@Entity
@Table(name = "kicker_live_matches")
public class KickerLiveMatches {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "UUID", updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", updatable = false, nullable = false)
    private KickerMatches match;

    @Column(name = "submission_id", updatable = false, nullable = false)
    private UUID submissionId;

    @Column(name = "starting_attacker_a_id", updatable = false)
    private UUID startingAttackerAId;

    @Column(name = "starting_attacker_b_id", updatable = false)
    private UUID startingAttackerBId;

    @ElementCollection
    @CollectionTable(
            name = "kicker_live_match_events",
            joinColumns = @JoinColumn(name = "live_match_id")
    )
    @OrderColumn(name = "event_index")
    private List<KickerLiveMatchEvent> events = new ArrayList<>();

    protected KickerLiveMatches() {
    }

    public KickerLiveMatches(KickerMatches match, UUID submissionId, UUID startingAttackerAId,
                             UUID startingAttackerBId, List<KickerLiveMatchEvent> events) {
        if (match == null) {
            throw new IllegalArgumentException("Match is required");
        }
        if (submissionId == null) {
            throw new IllegalArgumentException("Submission id is required");
        }
        if ((startingAttackerAId == null) != (startingAttackerBId == null)) {
            throw new IllegalArgumentException("Both teams or none must have a starting attacker");
        }
        if (events == null || events.isEmpty()) {
            throw new IllegalArgumentException("A live match must have at least one event");
        }
        this.match = match;
        this.submissionId = submissionId;
        this.startingAttackerAId = startingAttackerAId;
        this.startingAttackerBId = startingAttackerBId;
        this.events = new ArrayList<>(events);
    }

    public List<KickerLiveMatchEvent> getEvents() {
        return Collections.unmodifiableList(events);
    }
}
