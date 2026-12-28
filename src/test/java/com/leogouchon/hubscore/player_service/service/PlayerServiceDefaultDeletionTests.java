package com.leogouchon.hubscore.player_service.service;

import com.leogouchon.hubscore.player_service.exception.PlayerInUseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// No @Transactional: the service commits or rolls back its own transaction, against the real foreign keys.
@SpringBootTest(properties = "spring.config.location=classpath:/")
@ActiveProfiles({"test", "postgres"})
@Testcontainers(disabledWithoutDocker = true)
class PlayerServiceDefaultDeletionTests {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID OPPONENT = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID TEAM = UUID.fromString("00000000-0000-0000-0000-0000000000ff");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlayerService playerService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE users, kicker_matches, player_kicker_informations, player_team, teams, players CASCADE");
        insertPlayer(jdbcTemplate, PLAYER);
        insertPlayer(jdbcTemplate, OPPONENT);
        jdbcTemplate.update("INSERT INTO teams (id, name, shortname, is_kicker, is_squash) VALUES (?, 'Team', 'T', true, false)", TEAM);
        jdbcTemplate.update("INSERT INTO player_team (player_id, team_id) VALUES (?, ?)", PLAYER, TEAM);
        jdbcTemplate.update("""
                INSERT INTO player_kicker_informations (player_id, player_current_elo, player_current_seasonal_elo, version)
                VALUES (?, 1500, 1500, 0)
                """, PLAYER);
    }

    @Test
    void should_delete_player_with_team_and_kicker_informations_when_no_match() {
        playerService.deletePlayer(PLAYER);

        assertThat(count("players", "id")).isZero();
        assertThat(count("player_team", "player_id")).isZero();
        assertThat(count("player_kicker_informations", "player_id")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM teams", Integer.class)).isEqualTo(1);
    }

    @Test
    void should_keep_everything_when_player_has_a_match() {
        insertMatch(jdbcTemplate, UUID.randomUUID(), LocalDateTime.of(2026, 3, 2, 12, 0),
                PLAYER, null, OPPONENT, null, 10, 4);

        assertThatThrownBy(() -> playerService.deletePlayer(PLAYER)).isInstanceOf(PlayerInUseException.class);

        assertPlayerIsUntouched();
    }

    @Test
    void should_keep_everything_when_player_has_an_account() {
        jdbcTemplate.update("INSERT INTO users (id, email, role, players_id) VALUES (?, 'alice@example.com', 'USER', ?)",
                UUID.randomUUID(), PLAYER);

        assertThatThrownBy(() -> playerService.deletePlayer(PLAYER)).isInstanceOf(PlayerInUseException.class);

        assertPlayerIsUntouched();
    }

    private void assertPlayerIsUntouched() {
        assertThat(count("players", "id")).isEqualTo(1);
        assertThat(count("player_team", "player_id")).isEqualTo(1);
        assertThat(count("player_kicker_informations", "player_id")).isEqualTo(1);
    }

    private int count(String table, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, PLAYER);
    }
}
