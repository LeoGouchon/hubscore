package com.leogouchon.hubscore.kicker_match_service.repository.projection;

import java.util.UUID;

/**
 * Place (1 to 3, ties share a place) of a player in the final ranking of a finished season.
 */
public interface SeasonPodiumProjection {
    UUID getPlayerId();

    Integer getSeasonYear();

    Integer getSeasonQuarter();

    Integer getPlace();
}
