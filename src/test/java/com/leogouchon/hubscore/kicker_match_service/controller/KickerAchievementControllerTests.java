package com.leogouchon.hubscore.kicker_match_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerAchievementResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementService;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active, requests without a token: the route must be public.
@WebMvcTest(controllers = KickerAchievementController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class KickerAchievementControllerTests {
    private static final UUID PLAYER_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KickerAchievementService achievementService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_return_achievements_without_token() throws Exception {
        KickerAchievementResponseDTO wins = KickerAchievementResponseDTO.of("WINS",
                List.of(10, 25, 50, 100, 250, 500, 1000), 37,
                Map.of(1, Instant.parse("2025-03-04T12:31:00Z"), 2, Instant.parse("2025-06-20T18:02:00Z")),
                level -> level == 1 ? 0.5 : 0);
        when(achievementService.getPlayerAchievements(PLAYER_ID)).thenReturn(List.of(wins));

        mockMvc.perform(get("/api/v1/kicker/players/{playerId}/achievements", PLAYER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("WINS"))
                .andExpect(jsonPath("$[0].level").value(2))
                .andExpect(jsonPath("$[0].currentValue").value(37))
                .andExpect(jsonPath("$[0].levels.length()").value(7))
                .andExpect(jsonPath("$[0].levels[0].level").value(1))
                .andExpect(jsonPath("$[0].levels[0].threshold").value(10))
                .andExpect(jsonPath("$[0].levels[0].unlockedAt").value("2025-03-04T12:31:00Z"))
                .andExpect(jsonPath("$[0].levels[0].unlockedRatio").value(0.5))
                .andExpect(jsonPath("$[0].levels[2].unlockedAt").value(nullValue()))
                .andExpect(jsonPath("$[0].levels[2].unlockedRatio").value(0.0));
    }

    @Test
    void should_return_not_found_when_player_is_unknown() throws Exception {
        when(achievementService.getPlayerAchievements(PLAYER_ID)).thenThrow(new PlayerNotFoundException());

        mockMvc.perform(get("/api/v1/kicker/players/{playerId}/achievements", PLAYER_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Player not found"));
    }

    @Test
    void should_return_bad_request_with_generic_message_when_player_id_is_malformed() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/players/not-a-uuid/achievements"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'playerId'"))
                .andExpect(content().string(not(containsString("not-a-uuid"))))
                .andExpect(content().string(not(containsString("java."))));

        verifyNoInteractions(achievementService);
    }
}
