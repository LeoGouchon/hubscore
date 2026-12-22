package com.leogouchon.hubscore.kicker_match_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.kicker_match_service.dto.KickerMatchAccessCodeResponseDTO;
import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchAccessCode;
import com.leogouchon.hubscore.kicker_match_service.exception.KickerMatchAccessCodeAlreadyExistsException;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchAccessCodeService;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import com.leogouchon.hubscore.user_service.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active: jwt() gives the subject and the role of a signed-in user.
@WebMvcTest(controllers = KickerMatchAccessCodeController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class KickerMatchAccessCodeControllerTests {
    private static final UUID ADMIN_IDENTITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String CODES_URL = "/api/v1/admin/kicker-match-codes";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KickerMatchAccessCodeService accessCodeService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_create_code_when_user_is_admin() throws Exception {
        Users admin = new Users("admin@mail.com");
        when(userService.findByIdentityUserId(ADMIN_IDENTITY_ID)).thenReturn(Optional.of(admin));
        when(accessCodeService.createCode(eq("PUBLIC1"), eq(8), isNull(), same(admin)))
                .thenReturn(new KickerMatchAccessCodeResponseDTO(new KickerMatchAccessCode("PUBLIC1", admin, null)));

        mockMvc.perform(createCode("PUBLIC1", "ROLE_ADMIN"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.code").value("PUBLIC1"));

        verify(accessCodeService).createCode(eq("PUBLIC1"), eq(8), isNull(), same(admin));
    }

    @Test
    void should_return_bad_request_when_code_is_not_alphanumeric() throws Exception {
        mockMvc.perform(createCode("AB-12", "ROLE_ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.code").exists());

        verifyNoInteractions(accessCodeService);
    }

    @Test
    void should_return_400_when_new_code_is_shorter_than_6_characters() throws Exception {
        mockMvc.perform(createCode("ABCDE", "ROLE_ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.code").exists());

        verifyNoInteractions(accessCodeService);
    }

    @Test
    void should_return_400_when_generated_length_is_below_6() throws Exception {
        mockMvc.perform(post(CODES_URL)
                        .with(jwt().jwt(j -> j.subject(ADMIN_IDENTITY_ID.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"length\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length").exists());

        verifyNoInteractions(accessCodeService);
    }

    @Test
    void should_return_conflict_when_code_already_exists() throws Exception {
        when(userService.findByIdentityUserId(ADMIN_IDENTITY_ID)).thenReturn(Optional.of(new Users("admin@mail.com")));
        when(accessCodeService.createCode(any(), anyInt(), any(), any()))
                .thenThrow(new KickerMatchAccessCodeAlreadyExistsException("Access code already exists"));

        mockMvc.perform(createCode("PUBLIC1", "ROLE_ADMIN"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Access code already exists"));
    }

    @Test
    void should_return_unauthorized_when_creating_code_without_token() throws Exception {
        mockMvc.perform(post(CODES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("PUBLIC1")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accessCodeService);
    }

    @Test
    void should_forbid_code_creation_when_user_is_not_admin() throws Exception {
        mockMvc.perform(createCode("PUBLIC1", "ROLE_USER"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accessCodeService);
    }

    @Test
    void should_forbid_code_creation_when_token_has_no_hubscore_account() throws Exception {
        when(userService.findByIdentityUserId(ADMIN_IDENTITY_ID)).thenReturn(Optional.empty());

        mockMvc.perform(createCode("PUBLIC1", "ROLE_ADMIN"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accessCodeService);
    }

    private MockHttpServletRequestBuilder createCode(String code, String role) {
        return post(CODES_URL)
                .with(jwt().jwt(j -> j.subject(ADMIN_IDENTITY_ID.toString()))
                        .authorities(new SimpleGrantedAuthority(role)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(code));
    }

    private static String body(String code) {
        return "{\"code\":\"" + code + "\"}";
    }
}
