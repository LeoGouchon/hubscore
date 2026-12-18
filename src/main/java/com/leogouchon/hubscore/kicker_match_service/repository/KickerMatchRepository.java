package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.dto.DuoStatsDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.OpponentStatsDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.OverallStatsDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.PartnerStatsDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.DuoStatsProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.GlobalStatsResponseProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.LastKickerEloByDateProjection;
import com.leogouchon.hubscore.kicker_match_service.repository.projection.WinChanceMatchProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface KickerMatchRepository extends JpaRepository<KickerMatches, UUID>, JpaSpecificationExecutor<KickerMatches> {

    @Query(
            value = """
                    WITH filtered_pmf AS (
                        SELECT *
                        FROM mv_player_match_facts pmf
                        WHERE (:year IS NULL OR EXTRACT(YEAR FROM pmf.match_date) = :year)
                          AND (:quarter IS NULL OR EXTRACT(QUARTER FROM pmf.match_date) = :quarter)
                    ),
                    player_stats AS (
                        SELECT
                            player_id,
                            COUNT(*) AS total_matches,
                            SUM(CASE WHEN player_score = 10 THEN 1 ELSE 0 END) AS wins,
                            SUM(CASE WHEN player_score <> 10 THEN 1 ELSE 0 END) AS losses,
                            ROUND(
                                SUM(CASE WHEN player_score = 10 THEN 1 ELSE 0 END)::numeric
                                / COUNT(*),
                                2
                            ) AS win_rate,
                            MAX(match_date) AS last_match_date
                        FROM filtered_pmf
                        GROUP BY player_id
                    ),
                    ranked_players AS (
                        SELECT
                            ps.player_id,
                            RANK() OVER (ORDER BY pki.player_current_elo DESC) AS rank
                        FROM player_stats ps
                        JOIN player_kicker_informations pki
                          ON pki.player_id = ps.player_id
                        WHERE ps.total_matches >= :minRankedMatches
                          AND ps.last_match_date >= :activeSince
                    )
                    SELECT
                        ps.player_id AS playerId,
                        p.firstname,
                        p.lastname,
                        CASE
                            WHEN ps.total_matches >= :minRankedMatches THEN pki.player_current_elo
                            ELSE NULL
                        END AS currentElo,
                        ps.total_matches,
                        ps.wins,
                        ps.losses,
                        ps.win_rate,
                        COALESCE(rp.rank, 0) AS rank
                    FROM player_stats ps
                    JOIN players p ON p.id = ps.player_id
                    JOIN player_kicker_informations pki ON pki.player_id = ps.player_id
                    LEFT JOIN ranked_players rp ON rp.player_id = ps.player_id
                    ORDER BY rank;
                    """,
            nativeQuery = true
    )
    List<GlobalStatsResponseProjection> getGlobalKickerStats(
            @Param("year") Integer year,
            @Param("quarter") Integer quarter,
            @Param("minRankedMatches") int minRankedMatches,
            @Param("activeSince") LocalDateTime activeSince
    );

    @Query(
            value = """
                    WITH latest_per_player AS (
                        SELECT
                            pmf.player_id,
                            pmf.elo_after_match,
                            pmf.match_date,
                            ROW_NUMBER() OVER (
                                PARTITION BY pmf.player_id
                                ORDER BY pmf.match_date DESC
                            ) AS rn
                        FROM mv_player_match_facts pmf
                        WHERE pmf.match_date <= :date
                    ),
                    match_counts AS (
                        SELECT
                            player_id,
                            COUNT(*) AS total_matches
                        FROM mv_player_match_facts
                        WHERE match_date <= :date
                        GROUP BY player_id
                    ),
                    eligible_players AS (
                        SELECT
                            lpp.player_id,
                            lpp.elo_after_match,
                            lpp.match_date AS last_match_date
                        FROM latest_per_player lpp
                        JOIN match_counts mc
                          ON mc.player_id = lpp.player_id
                        WHERE lpp.rn = 1
                          AND mc.total_matches >= :minRankedMatches
                    ),
                    ranked_players AS (
                        SELECT
                            player_id,
                            RANK() OVER (ORDER BY elo_after_match DESC) AS rank
                        FROM eligible_players
                        WHERE last_match_date >= :activeSince
                    )
                    SELECT
                        ep.player_id   AS playerId,
                        ep.elo_after_match AS elo,
                        rp.rank
                    FROM eligible_players ep
                    LEFT JOIN ranked_players rp ON rp.player_id = ep.player_id
                    ORDER BY rp.rank NULLS LAST;
                    """,
            nativeQuery = true
    )
    List<LastKickerEloByDateProjection> getLatestKickerEloByDate(
            @Param("date") Timestamp date,
            @Param("minRankedMatches") int minRankedMatches,
            @Param("activeSince") LocalDateTime activeSince
    );

    @Query(value = """
                SELECT (pmf.player_score = 10) as win
                FROM mv_player_match_facts pmf
                WHERE pmf.player_id = :playerId
                ORDER BY pmf.match_date DESC
                LIMIT 5
            """, nativeQuery = true)
    List<Boolean> getLastFiveResultsByPlayerId(@Param("playerId") UUID playerId);

    // id breaks ties between matches recorded at the same instant: two recalculations give the same ELO.
    @Query(value = """
            SELECT * FROM kicker_matches
            ORDER BY created_at, id;
            """, nativeQuery = true)
    List<KickerMatches> getAllByOrderByCreatedAtAsc();

    // player2A and player2B are null in a singles match: LEFT JOIN keeps those matches; id makes the order stable.
    @Query("""
            SELECT m.id AS matchId,
                   m.createdAt AS playedAt,
                   m.scoreA AS scoreA,
                   m.scoreB AS scoreB,
                   p1a.id AS player1AId,
                   p2a.id AS player2AId,
                   p1b.id AS player1BId,
                   p2b.id AS player2BId
            FROM KickerMatches m
            JOIN m.player1A p1a
            LEFT JOIN m.player2A p2a
            JOIN m.player1B p1b
            LEFT JOIN m.player2B p2b
            ORDER BY m.createdAt, m.id
            """)
    List<WinChanceMatchProjection> findAllForWinChance();

    // Blocks match writes of other transactions, and another recalculation, until the commit; reads go on.
    @Modifying
    @Query(value = "LOCK TABLE kicker_matches IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockForEloRecalculation();

    @Query(value = """
            SELECT COUNT(*) FROM kicker_matches;
            """, nativeQuery = true)
    Integer getTotalMatches();

    @Query(value = """
                SELECT COUNT(DISTINCT player) AS total_players
                FROM (
                    SELECT player_one_team_a_id AS player FROM kicker_matches
                    UNION ALL
                    SELECT player_two_team_a_id FROM kicker_matches
                    UNION ALL
                    SELECT player_one_team_b_id FROM kicker_matches
                    UNION ALL
                    SELECT player_two_team_b_id FROM kicker_matches
                ) AS all_players;
            """, nativeQuery = true)
    Integer getTotalPlayers();

    @Query(value = """
            SELECT
                pmf.teammate_id AS id,
                p.firstname,
                p.lastname,
            
                COUNT(*) AS total_matches,
            
                SUM(CASE WHEN pmf.player_score = 10 THEN 1 ELSE 0 END) AS wins,
                SUM(CASE WHEN pmf.player_score < 10 THEN 1 ELSE 0 END) AS losses
            
            FROM mv_player_match_facts pmf
            JOIN players p ON p.id = pmf.teammate_id
            
            WHERE pmf.player_id = :playerId
            
            GROUP BY
                pmf.teammate_id,
                p.firstname,
                p.lastname;
            """, nativeQuery = true)
    List<PartnerStatsDTO> getPartnerStats(@Param("playerId") UUID playerId);


    @Query(value = """
                SELECT
                    opponent_id AS id,
                    p.firstname,
                    p.lastname,
            
                    SUM(CASE WHEN pmf.player_score = 10 THEN 1 ELSE 0 END) AS wins,
                    SUM(CASE WHEN pmf.player_score <> 10 THEN 1 ELSE 0 END)  AS losses
            
                FROM mv_player_match_facts pmf
                CROSS JOIN LATERAL unnest(pmf.opponents) AS opponent_id
                JOIN players p ON p.id = opponent_id
            
                WHERE pmf.player_id = :playerId
            
                GROUP BY
                    opponent_id,
                    p.firstname,
                    p.lastname;
            """, nativeQuery = true)
    List<OpponentStatsDTO> getOpponentStats(@Param("playerId") UUID playerId);

    @Query(value = """
            SELECT
                SUM(CASE WHEN pmf.player_score = 10 THEN 1 ELSE 0 END) AS wins,
                SUM(CASE WHEN pmf.player_score <> 10 THEN 1 ELSE 0 END) AS losses
            FROM mv_player_match_facts pmf
            WHERE pmf.player_id = :playerId;
            """, nativeQuery = true)
    OverallStatsDTO getAllTimeStats(@Param("playerId") UUID playerId);

    @Query(value = """
            SELECT p.id                                                                       AS player1_id,
                   t.id                                                                       AS player2_id,
                   p.firstname                                                                AS p1_firstname,
                   p.lastname                                                                 AS p1_lastname,
                   t.firstname                                                                AS p2_firstname,
                   t.lastname                                                                 AS p2_lastname,
                   COUNT(*)                                                                   AS matches,
                   COUNT(CASE WHEN pmf.player_score = 10 THEN 1 END)                          AS wins,
                   COUNT(CASE WHEN pmf.player_score != 10 THEN 1 END)                         AS losses,
                   SUM(pmf.elo_delta)                                                         AS elo_total,
                   AVG(pmf.elo_before_match)                                                  AS player_elo_avg,
                   AVG(pmf_mate.elo_before_match)                                             AS teammate_elo_avg,
                   AVG((pmf_opponent1.elo_before_match + pmf_opponent2.elo_before_match) / 2) AS opponent_elo_avg,
                   AVG(pmf.elo_delta)                                                         AS elo_gain_avg,
                   MAX(pmf.elo_delta)                                                         AS elo_gain_max,
                   MIN(pmf.elo_delta)                                                         AS elo_gain_min
            FROM mv_player_match_facts pmf
                     JOIN players p ON p.id = player_id
                     JOIN players t ON t.id = teammate_id
                     JOIN mv_player_match_facts pmf_mate
                          ON pmf.teammate_id = pmf_mate.player_id AND pmf.match_id = pmf_mate.match_id
                     JOIN mv_player_match_facts pmf_opponent1
                          ON pmf.opponent_one_id = pmf_opponent1.player_id AND pmf.match_id = pmf_opponent1.match_id
                     JOIN mv_player_match_facts pmf_opponent2
                          ON pmf.opponent_two_id = pmf_opponent2.player_id AND pmf.match_id = pmf_opponent2.match_id
            WHERE pmf.player_id < pmf.teammate_id
            GROUP BY 1, 2
            HAVING COUNT(*) >= 5
            ORDER BY elo_gain_avg DESC;
            """, nativeQuery = true)
    List<DuoStatsProjection> getDuoStats();
}
