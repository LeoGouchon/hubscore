package com.leogouchon.hubscore.user_service.controller;

import com.leogouchon.hubscore.common.config.SecurityConfig;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.exception.UserNotFoundException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityUserSynchronizer;
import com.leogouchon.hubscore.user_service.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Security filters active: jwt() gives the role of a signed-in user.
@WebMvcTest(controllers = UserController.class, properties = "spring.config.location=classpath:/")
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class UserControllerTests {
    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String USERS_PATH = "/api/v1/users";
    private static final String USER_PATH = USERS_PATH + "/" + USER_ID;
    private static final String EMAIL = "alice@example.com";
    private static final String VALID_BODY = "{\"email\":\"" + EMAIL + "\"}";
    private static final String INVALID_EMAIL_BODY = "{\"email\":\"not-an-email\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private IdentityUserSynchronizer identityUserSynchronizer;

    @ParameterizedTest
    @MethodSource("routes")
    void should_return_401_when_no_token(HttpMethod method, String path) throws Exception {
        mockMvc.perform(validRequest(method, path))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    @ParameterizedTest
    @MethodSource("routesWithRefusedRole")
    void should_return_403_when_role_is_not_admin(HttpMethod method, String path, String role) throws Exception {
        mockMvc.perform(validRequest(method, path).with(withRole(role)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void should_return_403_when_user_sends_invalid_email() throws Exception {
        mockMvc.perform(post(USERS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVALID_EMAIL_BODY)
                        .with(withRole("ROLE_USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void should_list_users_when_admin() throws Exception {
        when(userService.getUsers(0, 10))
                .thenReturn(new PageImpl<>(List.of(alice()), PageRequest.of(0, 10), 1));

        mockMvc.perform(get(USERS_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value(EMAIL));

        verify(userService).getUsers(0, 10);
    }

    @Test
    void should_return_user_when_admin() throws Exception {
        when(userService.getUserById(USER_ID)).thenReturn(alice());

        mockMvc.perform(get(USER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @Test
    void should_create_user_when_admin() throws Exception {
        when(userService.createUser(any())).thenReturn(alice());

        mockMvc.perform(validRequest(HttpMethod.POST, USERS_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/users/" + USER_ID));

        ArgumentCaptor<Users> sentUser = ArgumentCaptor.forClass(Users.class);
        verify(userService).createUser(sentUser.capture());
        assertThat(sentUser.getValue().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void should_update_user_when_admin() throws Exception {
        when(userService.updateUser(any())).thenReturn(alice());

        mockMvc.perform(validRequest(HttpMethod.PUT, USER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isCreated());

        ArgumentCaptor<Users> sentUser = ArgumentCaptor.forClass(Users.class);
        verify(userService).updateUser(sentUser.capture());
        assertThat(sentUser.getValue().getId()).isEqualTo(USER_ID);
        assertThat(sentUser.getValue().getEmail()).isEqualTo(EMAIL);
    }

    @Test
    void should_delete_user_when_admin() throws Exception {
        mockMvc.perform(delete(USER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isNoContent());

        verify(userService).deleteUser(USER_ID);
    }

    @Test
    void should_return_400_when_size_exceeds_50() throws Exception {
        mockMvc.perform(get(USERS_PATH).param("size", "51").with(withRole("ROLE_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").exists());

        verifyNoInteractions(userService);
    }

    @Test
    void should_return_400_when_email_is_invalid() throws Exception {
        mockMvc.perform(post(USERS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVALID_EMAIL_BODY)
                        .with(withRole("ROLE_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid email format"));

        verifyNoInteractions(userService);
    }

    @Test
    void should_return_404_when_user_does_not_exist() throws Exception {
        when(userService.getUserById(USER_ID)).thenReturn(null);

        mockMvc.perform(get(USER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void should_return_404_when_deleting_unknown_user() throws Exception {
        doThrow(new UserNotFoundException()).when(userService).deleteUser(USER_ID);

        mockMvc.perform(delete(USER_PATH).with(withRole("ROLE_ADMIN")))
                .andExpect(status().isNotFound());
    }

    private static Stream<Arguments> routes() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, USERS_PATH),
                Arguments.of(HttpMethod.GET, USER_PATH),
                Arguments.of(HttpMethod.POST, USERS_PATH),
                Arguments.of(HttpMethod.PUT, USER_PATH),
                Arguments.of(HttpMethod.DELETE, USER_PATH)
        );
    }

    private static Stream<Arguments> routesWithRefusedRole() {
        return Stream.of("ROLE_USER", "ROLE_MODERATOR")
                .flatMap(role -> routes().map(route -> Arguments.of(route.get()[0], route.get()[1], role)));
    }

    private static MockHttpServletRequestBuilder validRequest(HttpMethod method, String path) {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (method == HttpMethod.POST || method == HttpMethod.PUT) {
            builder.contentType(MediaType.APPLICATION_JSON).content(VALID_BODY);
        }
        return builder;
    }

    private static Users alice() {
        Users user = new Users(EMAIL);
        user.setId(USER_ID);
        return user;
    }

    private static RequestPostProcessor withRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority(role));
    }
}
