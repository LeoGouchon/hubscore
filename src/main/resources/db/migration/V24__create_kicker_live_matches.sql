CREATE TABLE kicker_live_matches
(
    id                     UUID NOT NULL,
    match_id               UUID NOT NULL,
    submission_id          UUID NOT NULL,
    starting_attacker_a_id UUID,
    starting_attacker_b_id UUID,

    CONSTRAINT pk_kicker_live_matches PRIMARY KEY (id),
    CONSTRAINT uq_kicker_live_matches_match_id UNIQUE (match_id),
    CONSTRAINT uq_kicker_live_matches_submission_id UNIQUE (submission_id),
    CONSTRAINT fk_kicker_live_matches_match
        FOREIGN KEY (match_id) REFERENCES kicker_matches (id) ON DELETE CASCADE,
    CONSTRAINT fk_kicker_live_matches_starting_attacker_a
        FOREIGN KEY (starting_attacker_a_id) REFERENCES players (id),
    CONSTRAINT fk_kicker_live_matches_starting_attacker_b
        FOREIGN KEY (starting_attacker_b_id) REFERENCES players (id),
    CONSTRAINT chk_kicker_live_matches_starting_attackers
        CHECK ((starting_attacker_a_id IS NULL) = (starting_attacker_b_id IS NULL))
);

CREATE TABLE kicker_live_match_events
(
    live_match_id   UUID        NOT NULL,
    event_index     INTEGER     NOT NULL,
    event_type      VARCHAR(16) NOT NULL,
    team            VARCHAR(1)  NOT NULL,
    player_id       UUID,
    player_position VARCHAR(16),
    elapsed_ms      INTEGER     NOT NULL,

    CONSTRAINT pk_kicker_live_match_events PRIMARY KEY (live_match_id, event_index),
    CONSTRAINT fk_kicker_live_match_events_live_match
        FOREIGN KEY (live_match_id) REFERENCES kicker_live_matches (id) ON DELETE CASCADE,
    CONSTRAINT fk_kicker_live_match_events_player
        FOREIGN KEY (player_id) REFERENCES players (id),
    CONSTRAINT chk_kicker_live_match_events_event_index CHECK (event_index >= 0),
    CONSTRAINT chk_kicker_live_match_events_event_type
        CHECK (event_type IN ('GOAL', 'OWN_GOAL', 'POSITION_SWAP')),
    CONSTRAINT chk_kicker_live_match_events_team CHECK (team IN ('A', 'B')),
    CONSTRAINT chk_kicker_live_match_events_player
        CHECK (event_type = 'GOAL'
            OR (event_type = 'OWN_GOAL' AND player_id IS NOT NULL)
            OR (event_type = 'POSITION_SWAP' AND player_id IS NULL)),
    CONSTRAINT chk_kicker_live_match_events_player_position
        CHECK (player_position IS NULL
            OR (player_position IN ('ATTACKER', 'DEFENDER') AND player_id IS NOT NULL)),
    CONSTRAINT chk_kicker_live_match_events_elapsed_ms CHECK (elapsed_ms >= 0)
);
