package com.leogouchon.hubscore.common.config;

import com.leogouchon.hubscore.kicker_match_service.controller.KickerMatchController;
import com.leogouchon.hubscore.kicker_match_service.service.KickerMatchService;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import com.leogouchon.hubscore.user_service.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// CORS and security headers come from SecurityConfig only; an existing controller gives the routes.
@WebMvcTest(controllers = KickerMatchController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class SecurityConfigTests {
    private static final String PUBLIC_MATCH_URL = "/api/v1/kicker/matches/public";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KickerMatchService matchService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_cache_preflight_for_one_hour_when_origin_is_allowed() throws Exception {
        mockMvc.perform(options(PUBLIC_MATCH_URL)
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("authorization")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("content-type")))
                .andExpect(header().string("Access-Control-Max-Age", "3600"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_reject_preflight_when_origin_is_not_allowed() throws Exception {
        mockMvc.perform(options(PUBLIC_MATCH_URL)
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        verifyNoInteractions(matchService);
    }

    @Test
    void should_not_send_hsts_when_request_is_secure() throws Exception {
        mockMvc.perform(get("/api/v1/kicker/matches/{id}", UUID.randomUUID()).secure(true))
                .andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
    }
}
