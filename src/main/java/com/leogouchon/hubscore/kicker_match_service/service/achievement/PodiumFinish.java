package com.leogouchon.hubscore.kicker_match_service.service.achievement;

import com.leogouchon.hubscore.kicker_match_service.service.KickerSeason;

import java.time.Instant;

/**
 * Place (1 to 3) of a player at the end of a finished season, awarded at {@code awardedAt} (the end of the season).
 */
public record PodiumFinish(KickerSeason season, int place, Instant awardedAt) {
}
