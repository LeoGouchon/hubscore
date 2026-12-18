CREATE TABLE kicker_match_win_chances
(
    match_id          UUID             NOT NULL,
    win_chance_team_a DOUBLE PRECISION NOT NULL,

    CONSTRAINT pk_kicker_match_win_chances PRIMARY KEY (match_id),
    CONSTRAINT fk_kicker_match_win_chances_match
        FOREIGN KEY (match_id) REFERENCES kicker_matches (id) ON DELETE CASCADE,
    CONSTRAINT chk_kicker_match_win_chances_win_chance_team_a CHECK (win_chance_team_a BETWEEN 0.01 AND 0.99)
);
