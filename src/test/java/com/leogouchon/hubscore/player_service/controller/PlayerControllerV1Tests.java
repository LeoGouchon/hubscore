package com.leogouchon.hubscore.player_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.player_service.dto.PlayerRequestDTO;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.exception.PlayerInUseException;
import com.leogouchon.hubscore.player_service.exception.PlayerNotFoundException;
import com.leogouchon.hubscore.player_service.service.PlayerService;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active: without a token, a route must be public; jwt() gives the role of a signed-in user.
@WebMvcTest(controllers = PlayerControllerV1.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class PlayerControllerV1Tests {
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID TEAM_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final String PLAYER_PATH = "/api/v1/players/" + PLAYER_ID;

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

    @Test
    void should_return_player_without_token() throws Exception {
        when(playerService.getPlayer(PLAYER_ID)).thenReturn(Optional.of(alice(PLAYER_ID)));

        mockMvc.perform(get(PLAYER_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PLAYER_ID.toString()));
    }

    @Test
    void should_return_401_when_creating_player_without_token() throws Exception {
        mockMvc.perform(createPlayerRequest("Alice"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_return_403_when_user_creates_player() throws Exception {
        mockMvc.perform(createPlayerRequest("Alice").with(withRole("ROLE_USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(playerService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_MODERATOR", "ROLE_ADMIN"})
    void should_create_player_when_role_is_allowed(String role) throws Exception {
        when(playerService.createPlayer(any())).thenReturn(alice(PLAYER_ID));

        mockMvc.perform(createPlayerRequest("Alice").with(withRole(role)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/players/" + PLAYER_ID))
                .andExpect(jsonPath("$.firstname").value("Alice"));

        ArgumentCaptor<PlayerRequestDTO> sentPlayer = ArgumentCaptor.forClass(PlayerRequestDTO.class);
        verify(playerService).createPlayer(sentPlayer.capture());
        assertThat(sentPlayer.getValue().getFirstname()).isEqualTo("Alice");
        assertThat(sentPlayer.getValue().getLastname()).isEqualTo("A");
        assertThat(sentPlayer.getValue().getTeamIds()).containsExactly(TEAM_ID);
    }

    @Test
    void should_return_400_when_firstname_is_blank() throws Exception {
        mockMvc.perform(createPlayerRequest("").with(withRole("ROLE_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstname").exists());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_return_401_when_deleting_player_without_token() throws Exception {
        mockMvc.perform(delete(PLAYER_PATH))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(playerService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_USER", "ROLE_MODERATOR"})
    void should_return_403_when_role_cannot_delete_player(String role) throws Exception {
        mockMvc.perform(delete(PLAYER_PATH).with(withRole(role)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(playerService);
    }

    @Test
    void should_delete_player_when_admin() throws Exception {
        mockMvc.perform(delete(PLAYER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isNoContent());

        verify(playerService).deletePlayer(PLAYER_ID);
    }

    @Test
    void should_return_404_when_deleting_unknown_player() throws Exception {
        doThrow(new PlayerNotFoundException()).when(playerService).deletePlayer(PLAYER_ID);

        mockMvc.perform(delete(PLAYER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void should_return_409_when_deleting_player_in_use() throws Exception {
        doThrow(new PlayerInUseException(null)).when(playerService).deletePlayer(PLAYER_ID);

        mockMvc.perform(delete(PLAYER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Player has matches or a linked account and cannot be deleted"));
    }

    private static MockHttpServletRequestBuilder createPlayerRequest(String firstname) {
        return post("/api/v1/players")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstname":"%s","lastname":"A","teamIds":["%s"]}
                        """.formatted(firstname, TEAM_ID));
    }

    private static RequestPostProcessor withRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority(role));
    }
}
