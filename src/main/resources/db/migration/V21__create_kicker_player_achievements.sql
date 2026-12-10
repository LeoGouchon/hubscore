CREATE TABLE kicker_player_achievements
(
    id               UUID        NOT NULL,
    player_id        UUID        NOT NULL,
    achievement_code VARCHAR(64) NOT NULL,
    current_value    INTEGER,
    version          BIGINT      NOT NULL DEFAULT 0,

    CONSTRAINT pk_kicker_player_achievements PRIMARY KEY (id),
    CONSTRAINT fk_kicker_player_achievements_player
        FOREIGN KEY (player_id) REFERENCES players (id) ON DELETE CASCADE,
    CONSTRAINT uq_kicker_player_achievements_player_code UNIQUE (player_id, achievement_code)
);

CREATE TABLE kicker_player_achievement_levels
(
    player_achievement_id UUID                     NOT NULL,
    level                 INTEGER                  NOT NULL,
    unlocked_at           TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT pk_kicker_player_achievement_levels PRIMARY KEY (player_achievement_id, level),
    CONSTRAINT fk_kicker_player_achievement_levels_player_achievement
        FOREIGN KEY (player_achievement_id) REFERENCES kicker_player_achievements (id) ON DELETE CASCADE,
    CONSTRAINT chk_kicker_player_achievement_levels_level CHECK (level >= 1)
);
