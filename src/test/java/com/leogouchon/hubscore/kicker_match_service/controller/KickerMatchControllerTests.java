package com.leogouchon.hubscore.kicker_match_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerLiveMatchEventRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO.EloBeforeMatchContext;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchResponseDTO.KickerMatchMetrics;
import com.leogouchon.hubscore.kicker_match_service.dto.PublicKickerMatchRequestDTO;
import com.leogouchon.hubscore.kicker_match_service.dto.controller_params.PlayerFilterDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.exception.InactiveKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.InvalidKickerMatchAccessCodeException;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerLiveMatchAlreadyExistsException;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchService;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import com.leogouchon.hubscore.user_service.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.A;
import static com.leogouchon.hubscore.kicker_match_service.entity.KickerTeam.B;
import static com.leogouchon.hubscore.testutil.TestKickerMatches.singlesMatch;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.goal;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.liveRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.publicSinglesRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.request;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.singlesRequest;
import static com.leogouchon.hubscore.testutil.TestKickerMatchRequests.swap;
import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static com.leogouchon.hubscore.testutil.TestPlayers.bob;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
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
@WebMvcTest(controllers = KickerMatchController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class KickerMatchControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private KickerMatchService matchService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_list_matches_without_token() throws Exception {
        KickerMatchResponseDTO match = matchWithWinChance(0.73);
        when(matchService.getMatches(anyInt(), anyInt(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(match), PageRequest.of(0, 10), 1));

        mockMvc.perform(get("/api/v1/kicker/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(match.getId().toString()))
                .andExpect(jsonPath("$.content[0].winChanceTeamA").value(0.73))
                .andExpect(jsonPath("$.content[0].winChanceTeamB").value(0.27))
                .andExpect(jsonPath("$.content[0].live").doesNotExist());
    }

    @Test
    void should_return_match_without_token() throws Exception {
        KickerMatchResponseDTO match = matchWithWinChance(0.73);
        when(matchService.getMatchResponseDTO(match.getId())).thenReturn(Optional.of(match));

        mockMvc.perform(get("/api/v1/kicker/matches/{id}", match.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(match.getId().toString()))
                .andExpect(jsonPath("$.winChanceTeamA").value(0.73))
                .andExpect(jsonPath("$.winChanceTeamB").value(0.27))
                .andExpect(jsonPath("$.live").doesNotExist());
    }

    @Test
    void should_create_public_match_with_access_code() throws Exception {
        UUID matchId = UUID.randomUUID();
        UUID playerAId = UUID.randomUUID();
        UUID playerBId = UUID.randomUUID();
        KickerMatches createdMatch = singlesMatch(matchId, alice(playerAId), bob(playerBId), 10, 6);

        PublicKickerMatchRequestDTO request = publicSinglesRequest("public-code", playerAId, playerBId, 10, 6);

        when(matchService.createMatchWithCode(eq("public-code"), any())).thenReturn(createdMatch);
        when(matchService.getMatchResponseDTO(matchId))
                .thenReturn(Optional.of(new KickerMatchResponseDTO(createdMatch, 0, 0)));

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/kicker/matches/" + matchId))
                .andExpect(jsonPath("$.id").value(matchId.toString()))
                .andExpect(jsonPath("$.player1A.id").value(playerAId.toString()))
                .andExpect(jsonPath("$.player1B.id").value(playerBId.toString()))
                .andExpect(jsonPath("$.scoreA").value(10))
                .andExpect(jsonPath("$.scoreB").value(6));

        ArgumentCaptor<KickerMatchRequestDTO> captor = ArgumentCaptor.forClass(KickerMatchRequestDTO.class);
        verify(matchService).createMatchWithCode(eq("public-code"), captor.capture());
        assertThat(captor.getValue().player1AId()).isEqualTo(playerAId);
        assertThat(captor.getValue().player1BId()).isEqualTo(playerBId);
    }

    @Test
    void should_return_unauthorized_when_public_access_code_is_invalid() throws Exception {
        UUID playerAId = UUID.randomUUID();
        UUID playerBId = UUID.randomUUID();
        PublicKickerMatchRequestDTO request = publicSinglesRequest("bad-code", playerAId, playerBId, 10, 6);

        when(matchService.createMatchWithCode(eq("bad-code"), any()))
                .thenThrow(new InvalidKickerMatchAccessCodeException("Invalid access code"));

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid access code"));
    }

    @Test
    void should_return_same_401_when_access_code_is_inactive() throws Exception {
        PublicKickerMatchRequestDTO request = publicSinglesRequest("revoked-code", UUID.randomUUID(), UUID.randomUUID(), 10, 6);
        when(matchService.createMatchWithCode(eq("revoked-code"), any()))
                .thenThrow(new InactiveKickerMatchAccessCodeException("Access code is not active"));

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid access code"));
    }

    @Test
    void should_log_client_ip_without_code_when_access_code_is_rejected(CapturedOutput output) throws Exception {
        PublicKickerMatchRequestDTO request = publicSinglesRequest("SECRET42", UUID.randomUUID(), UUID.randomUUID(), 10, 6);
        when(matchService.createMatchWithCode(eq("SECRET42"), any()))
                .thenThrow(new InactiveKickerMatchAccessCodeException("Access code is not active"));

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .with(req -> {
                            req.setRemoteAddr("203.0.113.7");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());

        assertThat(output).contains("203.0.113.7").contains("reason=inactive").doesNotContain("SECRET42");
    }

    @Test
    void should_return_400_when_public_code_exceeds_64_characters() throws Exception {
        PublicKickerMatchRequestDTO request = publicSinglesRequest("A".repeat(65), UUID.randomUUID(), UUID.randomUUID(), 10, 6);

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.code").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_public_match_score_is_missing() throws Exception {
        PublicKickerMatchRequestDTO request = new PublicKickerMatchRequestDTO(
                "SECRET42", request(UUID.randomUUID(), null, UUID.randomUUID(), null, null, 6));

        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors['match.scoreA']").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_match_score_is_missing() throws Exception {
        KickerMatchRequestDTO request = request(UUID.randomUUID(), null, UUID.randomUUID(), null, 10, null);

        mockMvc.perform(post("/api/v1/kicker/matches")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.scoreB").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_pass_creator_when_signed_in_user_creates_match() throws Exception {
        UUID identityUserId = UUID.randomUUID();
        Users user = new Users("user@mail.com");
        when(userService.findByIdentityUserId(identityUserId)).thenReturn(Optional.of(user));
        KickerMatches createdMatch = stubSignedInMatchCreation();

        mockMvc.perform(post("/api/v1/kicker/matches")
                        .with(jwt().jwt(j -> j.subject(identityUserId.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singlesRequest(
                                createdMatch.getPlayer1A().getId(), createdMatch.getPlayer1B().getId(), 10, 6))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(createdMatch.getId().toString()));

        verify(matchService).createMatch(any(), any(), any(), any(), eq(10), eq(6), same(user));
    }

    @Test
    void should_create_match_without_creator_when_token_has_no_hubscore_account() throws Exception {
        UUID identityUserId = UUID.randomUUID();
        when(userService.findByIdentityUserId(identityUserId)).thenReturn(Optional.empty());
        KickerMatches createdMatch = stubSignedInMatchCreation();

        mockMvc.perform(post("/api/v1/kicker/matches")
                        .with(jwt().jwt(j -> j.subject(identityUserId.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singlesRequest(
                                createdMatch.getPlayer1A().getId(), createdMatch.getPlayer1B().getId(), 10, 6))))
                .andExpect(status().isCreated());

        verify(matchService).createMatch(any(), any(), any(), any(), eq(10), eq(6), isNull());
    }

    @Test
    void should_return_unauthorized_when_creating_match_without_token() throws Exception {
        mockMvc.perform(post("/api/v1/kicker/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singlesRequest(
                                UUID.randomUUID(), UUID.randomUUID(), 10, 6))))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_create_live_match_when_user_is_signed_in() throws Exception {
        UUID identityUserId = UUID.randomUUID();
        Users user = new Users("user@mail.com");
        when(userService.findByIdentityUserId(identityUserId)).thenReturn(Optional.of(user));
        KickerMatchRequestDTO request = singlesLiveRequest();
        KickerMatches createdMatch = stubLiveMatchCreation();

        mockMvc.perform(post("/api/v1/kicker/matches")
                        .with(jwt().jwt(j -> j.subject(identityUserId.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/kicker/matches/" + createdMatch.getId()))
                .andExpect(jsonPath("$.id").value(createdMatch.getId().toString()))
                .andExpect(jsonPath("$.live").doesNotExist());

        verify(matchService).createLiveMatch(eq(request), same(user));
        verify(matchService, never()).createMatch(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void should_create_classic_match_when_live_is_null() throws Exception {
        KickerMatches createdMatch = stubSignedInMatchCreation();
        ObjectNode body = objectMapper.valueToTree(singlesRequest(
                createdMatch.getPlayer1A().getId(), createdMatch.getPlayer1B().getId(), 10, 6));
        body.putNull("live");

        postMatch(body).andExpect(status().isCreated());

        verify(matchService).createMatch(any(), any(), any(), any(), eq(10), eq(6), isNull());
        verify(matchService, never()).createLiveMatch(any(), any());
    }

    @Test
    void should_return_409_when_live_match_is_already_recorded() throws Exception {
        when(matchService.createLiveMatch(any(), any()))
                .thenThrow(new KickerLiveMatchAlreadyExistsException("Live match already recorded"));

        postMatch(singlesLiveRequest())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Live match already recorded"))
                .andExpect(jsonPath("$.live").doesNotExist());
    }

    @Test
    void should_return_400_when_live_rule_is_violated() throws Exception {
        when(matchService.createLiveMatch(any(), any()))
                .thenThrow(new IllegalArgumentException("The score does not match the events"));

        postMatch(singlesLiveRequest())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The score does not match the events"));
    }

    @ParameterizedTest
    @CsvSource({"type,", "team,", "elapsedMs,", "elapsedMs, -1", "elapsedMs, 7200001"})
    void should_return_400_when_live_event_is_invalid(String field, Integer value) throws Exception {
        ObjectNode body = objectMapper.valueToTree(singlesLiveRequest());
        ((ObjectNode) body.at("/live/events/0")).put(field, value);

        postMatch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors['live.events[0]." + field + "']").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_live_event_is_null() throws Exception {
        ObjectNode body = objectMapper.valueToTree(singlesLiveRequest());
        ((ArrayNode) body.at("/live/events")).setNull(0);

        postMatch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_live_event_type_is_unknown() throws Exception {
        ObjectNode body = objectMapper.valueToTree(singlesLiveRequest());
        ((ObjectNode) body.at("/live/events/0")).put("type", "PENALTY");

        postMatch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_live_id_is_missing() throws Exception {
        ObjectNode body = objectMapper.valueToTree(singlesLiveRequest());
        ((ObjectNode) body.get("live")).remove("id");

        postMatch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['live.id']").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_live_events_are_empty() throws Exception {
        ObjectNode body = objectMapper.valueToTree(singlesLiveRequest());
        ((ArrayNode) body.at("/live/events")).removeAll();

        postMatch(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['live.events']").exists());

        verifyNoInteractions(matchService);
    }

    // nginx refuses a body over 16 KB
    @Test
    void should_accept_50_events_and_two_hours_in_less_than_16_kb() throws Exception {
        stubLiveMatchCreation();
        String body = objectMapper.writeValueAsString(doublesLiveRequest(31));

        assertThat(body.getBytes(StandardCharsets.UTF_8)).hasSizeLessThan(16_384);
        postMatch(objectMapper.readTree(body)).andExpect(status().isCreated());
    }

    @Test
    void should_return_400_when_live_has_51_events() throws Exception {
        postMatch(doublesLiveRequest(32))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['live.events']").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_unauthorized_when_creating_live_match_without_token() throws Exception {
        mockMvc.perform(post("/api/v1/kicker/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singlesLiveRequest())))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(matchService);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void should_return_400_when_live_is_sent_with_access_code(boolean validLive) throws Exception {
        ObjectNode body = objectMapper.valueToTree(new PublicKickerMatchRequestDTO("SECRET42", singlesLiveRequest()));
        if (!validLive) {
            ((ObjectNode) body.get("match")).putObject("live");
        }

        ResultActions result = mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));
        if (validLive) {
            result.andExpect(jsonPath("$.errors['match.live']")
                    .value("A live match cannot be recorded with an access code"));
        }

        verifyNoInteractions(matchService);
    }

    @Test
    void should_delete_match_when_user_is_admin() throws Exception {
        UUID matchId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/kicker/matches/{id}", matchId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        verify(matchService).deleteMatch(matchId);
    }

    @Test
    void should_forbid_match_deletion_when_user_is_not_admin() throws Exception {
        mockMvc.perform(delete("/api/v1/kicker/matches/{id}", UUID.randomUUID())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_forbid_elo_recalculation_when_user_is_not_admin() throws Exception {
        mockMvc.perform(post("/api/v1/kicker/matches/recalculate-elo")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_unauthorized_when_deleting_without_token() throws Exception {
        mockMvc.perform(delete("/api/v1/kicker/matches/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_size_exceeds_50() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/matches").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.size").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_body_is_malformed_json() throws Exception {
        mockMvc.perform(post("/api/v1/kicker/matches/public")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bad Request"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_page_is_not_a_number() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/matches").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'page'"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_player_ids_exceed_20() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/matches").param("playerIds", randomUuids(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.playerIds").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_list_matches_when_player_ids_count_is_20() throws Exception {
        when(matchService.getMatches(anyInt(), anyInt(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        mockMvc.perform(get("/api/v1/kicker/matches").param("playerIds", randomUuids(20)))
                .andExpect(status().isOk());
    }

    // an index past the binder's auto-grow limit fails during binding, before @Size can reject the list
    @Test
    void should_return_400_when_filter_index_is_out_of_bounds() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/matches")
                        .param("operator", "OR")
                        .param("groups[100000].playerIds[0]", UUID.randomUUID().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'groups[100000]'"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_without_class_name_or_value_when_filter_value_cannot_be_converted() throws Exception {
        String body = mockMvc.perform(get("/api/v1/kicker/matches")
                        .param("operator", "XYZ")
                        .param("groups[0].playerIds[0]", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.operator").value("Invalid value"))
                .andExpect(jsonPath("$.errors['groups[0].playerIds[0]']").value("Invalid value"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("com.leogouchon", "java.", "XYZ", "abc");
        verifyNoInteractions(matchService);
    }

    // the filter binds unprefixed names (operator, groups[i]...); the "filter." prefix is ignored, see docs/tech-debt.md
    @Test
    void should_return_400_when_filter_groups_exceed_10() throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/kicker/matches").param("operator", "OR");
        for (int group = 0; group < 11; group++) {
            request.param("groups[" + group + "].operator", "OR")
                    .param("groups[" + group + "].playerIds[0]", UUID.randomUUID().toString());
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.groups").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_return_400_when_filter_group_has_more_than_20_players() throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/kicker/matches")
                .param("operator", "AND")
                .param("groups[0].operator", "OR");
        String[] playerIds = randomUuids(21);
        for (int index = 0; index < playerIds.length; index++) {
            request.param("groups[0].playerIds[" + index + "]", playerIds[index]);
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors['groups[0].playerIds']").exists());

        verifyNoInteractions(matchService);
    }

    @Test
    void should_pass_filter_groups_to_service_when_filter_is_within_bounds() throws Exception {
        when(matchService.getMatches(anyInt(), anyInt(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        String[] playerIds = randomUuids(2);

        mockMvc.perform(get("/api/v1/kicker/matches")
                        .param("operator", "AND")
                        .param("groups[0].operator", "WITH")
                        .param("groups[0].playerIds[0]", playerIds[0])
                        .param("groups[0].playerIds[1]", playerIds[1]))
                .andExpect(status().isOk());

        ArgumentCaptor<PlayerFilterDTO> filter = ArgumentCaptor.forClass(PlayerFilterDTO.class);
        verify(matchService).getMatches(anyInt(), anyInt(), any(), filter.capture(), any(), any());
        assertThat(filter.getValue().isPlayerFilterConform()).isTrue();
    }

    private ResultActions postMatch(Object body) throws Exception {
        return mockMvc.perform(post("/api/v1/kicker/matches")
                .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private static KickerMatchRequestDTO singlesLiveRequest() {
        UUID playerA = UUID.randomUUID();
        return liveRequest(singlesRequest(playerA, UUID.randomUUID(), 10, 0), UUID.randomUUID(), null, null,
                Collections.nCopies(10, goal(A, playerA, 1000)));
    }

    // 10-9 with a scorer for each goal, every event at the latest time allowed
    private static KickerMatchRequestDTO doublesLiveRequest(int swaps) {
        UUID attackerA = UUID.randomUUID();
        UUID attackerB = UUID.randomUUID();
        List<KickerLiveMatchEventRequestDTO> events = new ArrayList<>(Collections.nCopies(swaps, swap(A, 7_200_000)));
        events.addAll(Collections.nCopies(9, goal(B, attackerB, 7_200_000)));
        events.addAll(Collections.nCopies(10, goal(A, attackerA, 7_200_000)));
        return liveRequest(request(attackerA, UUID.randomUUID(), attackerB, UUID.randomUUID(), 10, 9),
                UUID.randomUUID(), attackerA, attackerB, events);
    }

    private KickerMatches stubLiveMatchCreation() {
        KickerMatches createdMatch = singlesMatch(UUID.randomUUID(), alice(UUID.randomUUID()), bob(UUID.randomUUID()), 10, 0);
        when(matchService.createLiveMatch(any(), any())).thenReturn(createdMatch);
        when(matchService.getMatchResponseDTO(createdMatch.getId()))
                .thenReturn(Optional.of(new KickerMatchResponseDTO(createdMatch, 0, 0)));
        return createdMatch;
    }

    private KickerMatches stubSignedInMatchCreation() {
        KickerMatches createdMatch = singlesMatch(UUID.randomUUID(), alice(UUID.randomUUID()), bob(UUID.randomUUID()), 10, 6);
        when(matchService.createMatch(any(), any(), any(), any(), any(), any(), any())).thenReturn(createdMatch);
        when(matchService.getMatchResponseDTO(createdMatch.getId()))
                .thenReturn(Optional.of(new KickerMatchResponseDTO(createdMatch, 0, 0)));
        return createdMatch;
    }

    private static String[] randomUuids(int count) {
        return IntStream.range(0, count).mapToObj(index -> UUID.randomUUID().toString()).toArray(String[]::new);
    }

    private static KickerMatchResponseDTO matchWithWinChance(double winChanceTeamA) {
        KickerMatches match = singlesMatch(UUID.randomUUID(), alice(UUID.randomUUID()), bob(UUID.randomUUID()), 10, 6);
        KickerMatchMetrics metrics = new KickerMatchMetrics(0, 0, null, null, winChanceTeamA, 1 - winChanceTeamA);
        return new KickerMatchResponseDTO(match, metrics, EloBeforeMatchContext.empty());
    }
}
