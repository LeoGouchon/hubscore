package com.leogouchon.hubscore.user_service.service;

import com.leogouchon.hubscore.common.config.IdentityProvisioningProperties;
import com.leogouchon.hubscore.player_service.entity.Players;
import com.leogouchon.hubscore.player_service.repository.PlayerRepository;
import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.exception.InvalidProvisioningSecretException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.impl.IdentityProvisioningServiceDefault;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static com.leogouchon.hubscore.testutil.TestPlayers.alice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class IdentityProvisioningServiceDefaultTests {
    private static final String SECRET = "a".repeat(32);
    private static final UUID IDENTITY_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private UserRepository userRepository;
    private PlayerRepository playerRepository;
    private IdentityProvisioningServiceDefault service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        playerRepository = mock(PlayerRepository.class);
        service = new IdentityProvisioningServiceDefault(userRepository, playerRepository,
                Validation.buildDefaultValidatorFactory().getValidator(), new IdentityProvisioningProperties(SECRET));
    }

    @Test
    void should_reject_provisioning_when_secret_is_wrong_with_same_length() {
        assertThatThrownBy(() -> service.provision("b".repeat(32), request(PLAYER_ID)))
                .isInstanceOf(InvalidProvisioningSecretException.class)
                .hasMessage("Invalid provisioning secret");
        verifyNoInteractions(userRepository, playerRepository);
    }

    @Test
    void should_reject_provisioning_when_secret_is_null() {
        assertThatThrownBy(() -> service.provision(null, request(PLAYER_ID)))
                .isInstanceOf(InvalidProvisioningSecretException.class)
                .hasMessage("Invalid provisioning secret");
        verifyNoInteractions(userRepository, playerRepository);
    }

    @Test
    void should_reject_secret_before_validating_body_when_secret_is_wrong_and_body_invalid() {
        IdentityUserProvisionRequestDTO invalid = new IdentityUserProvisionRequestDTO(null, "not-an-email", null, null, null);

        assertThatThrownBy(() -> service.provision("b".repeat(32), invalid))
                .isInstanceOf(InvalidProvisioningSecretException.class);
        verifyNoInteractions(userRepository, playerRepository);
    }

    @Test
    void should_reject_invalid_body_when_secret_is_valid() {
        IdentityUserProvisionRequestDTO invalid = new IdentityUserProvisionRequestDTO(null, "not-an-email", null, null, null);

        assertThatThrownBy(() -> service.provision(SECRET, invalid))
                .isInstanceOfSatisfying(ConstraintViolationException.class, e -> assertThat(e.getConstraintViolations())
                        .extracting(violation -> violation.getPropertyPath().toString())
                        .containsExactlyInAnyOrder("identityUserId", "email"));
        verifyNoInteractions(userRepository, playerRepository);
    }

    @Test
    void should_save_new_user_linked_to_player_when_secret_is_valid() {
        Players player = alice(PLAYER_ID);
        when(userRepository.findByIdentityUserId(IDENTITY_USER_ID)).thenReturn(Optional.empty());
        when(playerRepository.findById(PLAYER_ID)).thenReturn(Optional.of(player));

        service.provision(SECRET, request(PLAYER_ID));

        ArgumentCaptor<Users> saved = ArgumentCaptor.forClass(Users.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getIdentityUserId()).isEqualTo(IDENTITY_USER_ID);
        assertThat(saved.getValue().getEmail()).isEqualTo("alice@mail.com");
        assertThat(saved.getValue().getPlayer()).isSameAs(player);
        assertThat(player.getFirstname()).isEqualTo("Alicia");
        assertThat(player.getLastname()).isEqualTo("Doe");
    }

    @Test
    void should_update_email_of_existing_user_when_secret_is_valid() {
        Users existing = new Users("old@mail.com");
        existing.setIdentityUserId(IDENTITY_USER_ID);
        when(userRepository.findByIdentityUserId(IDENTITY_USER_ID)).thenReturn(Optional.of(existing));

        service.provision(SECRET, request(null));

        verify(userRepository).save(existing);
        assertThat(existing.getEmail()).isEqualTo("alice@mail.com");
        assertThat(existing.getPlayer()).isNull();
        verifyNoInteractions(playerRepository);
    }

    private static IdentityUserProvisionRequestDTO request(UUID playerId) {
        return new IdentityUserProvisionRequestDTO(IDENTITY_USER_ID, "alice@mail.com", "Alicia", "Doe", playerId);
    }
}
