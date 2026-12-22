package com.leogouchon.hubscore.kicker_match_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.kicker_match_service.service.EloMatrixService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerStatService;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = KickerStatsController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class KickerStatsControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KickerStatService kickerStatService;

    @MockitoBean
    private EloMatrixService eloMatrixService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_return_500_without_internal_message_when_service_fails_unexpectedly() throws Exception {
        when(kickerStatService.getGlobalStats()).thenThrow(new RuntimeException("SQL: select * from players"));

        mockMvc.perform(get("/api/v1/kicker/stats/global"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Unexpected error"))
                .andExpect(content().string(not(containsString("SQL"))));
    }

    @Test
    void should_return_404_when_player_stats_of_unknown_player() throws Exception {
        UUID playerId = UUID.randomUUID();
        when(kickerStatService.getPlayerStats(playerId)).thenThrow(new PlayerNotFoundException());

        mockMvc.perform(get("/api/v1/kicker/stats/player/{id}", playerId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Player not found"));
    }

    @Test
    void should_return_409_when_data_integrity_is_violated() throws Exception {
        when(kickerStatService.getGlobalStats())
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mockMvc.perform(get("/api/v1/kicker/stats/global"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Conflict"))
                .andExpect(content().string(not(containsString("duplicate key"))));
    }
}
