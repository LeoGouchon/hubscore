package com.leogouchon.hubscore.user_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;
import com.leogouchon.hubscore.user_service.exception.InvalidProvisioningSecretException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityProvisioningService;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active: the route is public, the secret header is the only credential.
@WebMvcTest(controllers = IdentityProvisioningController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class IdentityProvisioningControllerTests {
    private static final String URL = "/api/internal/identity-users";
    private static final String HEADER = "X-Identity-Provisioning-Secret";
    private static final String SECRET = "provided-secret-value";
    private static final UUID IDENTITY_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final String VALID_BODY = """
            {"identityUserId":"%s","email":"alice@mail.com","firstName":"Alice","lastName":"Doe","playerId":"%s"}
            """.formatted(IDENTITY_USER_ID, PLAYER_ID);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IdentityProvisioningService identityProvisioningService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @Test
    void should_provision_user_when_secret_and_body_are_valid() throws Exception {
        mockMvc.perform(post(URL).header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        verify(identityProvisioningService).provision(SECRET, new IdentityUserProvisionRequestDTO(
                IDENTITY_USER_ID, "alice@mail.com", "Alice", "Doe", PLAYER_ID));
    }

    @Test
    void should_return_401_when_secret_is_wrong() throws Exception {
        doThrow(new InvalidProvisioningSecretException())
                .when(identityProvisioningService).provision(eq("wrong"), any());

        mockMvc.perform(post(URL).header(HEADER, "wrong").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid provisioning secret"));
    }

    // the body is validated by the service after the secret: a caller without it gets no field errors
    @Test
    void should_return_401_without_field_errors_when_body_is_invalid_and_secret_is_wrong() throws Exception {
        doThrow(new InvalidProvisioningSecretException())
                .when(identityProvisioningService).provision(eq("wrong"), any());

        mockMvc.perform(post(URL).header(HEADER, "wrong").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid provisioning secret"))
                .andExpect(jsonPath("$.errors.email").doesNotExist());
    }

    @Test
    void should_return_400_with_field_errors_when_service_rejects_body() throws Exception {
        IdentityUserProvisionRequestDTO invalid = new IdentityUserProvisionRequestDTO(IDENTITY_USER_ID, "not-an-email",
                null, null, null);
        doThrow(new ConstraintViolationException(Validation.buildDefaultValidatorFactory().getValidator().validate(invalid)))
                .when(identityProvisioningService).provision(eq(SECRET), any());

        mockMvc.perform(post(URL).header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identityUserId\":\"%s\",\"email\":\"not-an-email\"}".formatted(IDENTITY_USER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void should_return_401_when_secret_header_is_missing() throws Exception {
        doThrow(new InvalidProvisioningSecretException())
                .when(identityProvisioningService).provision(isNull(), any());

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid provisioning secret"));
    }
}
