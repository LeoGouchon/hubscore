package com.leogouchon.hubscore.player_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active: without a token, a route must be public; jwt() gives the role of a signed-in user.
@WebMvcTest(controllers = PlayerControllerV1.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class PlayerControllerV1Tests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlayerService playerService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_list_players_without_token() throws Exception {
        Players player = alice(UUID.randomUUID());
        when(playerService.getPlayers(anyInt(), anyInt(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(player), PageRequest.of(0, 10), 1));

        mockMvc.perform(get("/api/v1/players"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(player.getId().toString()));
    }

    @Test
    void should_return_400_when_size_exceeds_50() throws Exception {
        mockMvc.perform(get("/api/v1/players").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.size").exists());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_return_401_when_listing_unlinked_players_without_token() throws Exception {
        mockMvc.perform(get("/api/v1/players/unlinked"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_return_403_when_user_lists_unlinked_players() throws Exception {
        mockMvc.perform(get("/api/v1/players/unlinked").with(withRole("ROLE_USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_list_unlinked_players_when_moderator() throws Exception {
        Players player = alice(UUID.randomUUID());
        when(playerService.getUnassociatedPlayers("kicker", "team-1")).thenReturn(List.of(player));

        mockMvc.perform(get("/api/v1/players/unlinked")
                        .param("sport", "kicker")
                        .param("teamId", "team-1")
                        .with(withRole("ROLE_MODERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(player.getId().toString()));

        verify(playerService).getUnassociatedPlayers("kicker", "team-1");
    }

    @Test
    void should_list_unlinked_players_when_admin() throws Exception {
        Players player = alice(UUID.randomUUID());
        when(playerService.getUnassociatedPlayers(null, null)).thenReturn(List.of(player));

        mockMvc.perform(get("/api/v1/players/unlinked").with(withRole("ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(player.getId().toString()));
    }

    private static RequestPostProcessor withRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority(role));
    }
}
