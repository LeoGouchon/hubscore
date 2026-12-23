package com.leogouchon.hubscore.kicker_match_service.repository;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRows.insertPlayer;
import static org.assertj.core.api.Assertions.assertThat;

// Without Spring: the context would apply every migration before the test can insert a match.
@Testcontainers(disabledWithoutDocker = true)
class KickerLiveMatchMigrationTests {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Test
    void should_keep_existing_matches_when_migrating() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        FluentConfiguration flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
        flyway.target("23").load().migrate();
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        insertPlayer(jdbcTemplate, playerA);
        insertPlayer(jdbcTemplate, playerB);
        insertMatch(jdbcTemplate, UUID.randomUUID(), LocalDateTime.of(2026, 4, 1, 12, 0),
                playerA, null, playerB, null, 10, 4);
        Map<String, Object> matchBefore = jdbcTemplate.queryForMap("SELECT * FROM kicker_matches");

        flyway.target("latest").load().migrate();

        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kicker_matches")).isEqualTo(matchBefore);
        assertThat(count(jdbcTemplate, "kicker_live_matches")).isZero();
        assertThat(count(jdbcTemplate, "kicker_live_match_events")).isZero();
    }

    private static Integer count(JdbcTemplate jdbcTemplate, String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
