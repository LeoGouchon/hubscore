package com.leogouchon.hubscore.user_service.service;

import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.impl.UserServiceDefault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserServiceDefaultTests {
    private static final UUID IDENTITY_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private UserRepository userRepository;
    private UserServiceDefault service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        service = new UserServiceDefault(userRepository);
    }

    @Test
    void should_return_user_when_identity_user_id_is_known() {
        Users user = new Users("user@mail.com");
        when(userRepository.findByIdentityUserId(IDENTITY_USER_ID)).thenReturn(Optional.of(user));

        assertThat(service.findByIdentityUserId(IDENTITY_USER_ID)).containsSame(user);
    }

    @Test
    void should_return_empty_when_identity_user_id_is_unknown() {
        when(userRepository.findByIdentityUserId(IDENTITY_USER_ID)).thenReturn(Optional.empty());

        assertThat(service.findByIdentityUserId(IDENTITY_USER_ID)).isEmpty();
    }
}
