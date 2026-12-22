package com.leogouchon.hubscore.user_service.entity;

import com.leogouchon.hubscore.player_service.entity.Players;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class UserTests {
    @Test
    public void testConstructor() {
        Users user = new Users("john.doe@mail.com");
        assertNotNull(user);
        assertEquals("john.doe@mail.com", user.getEmail());
    }

    @Test
    public void testConstructorWithNullEmail() {
        Exception exception = assertThrows(NullPointerException.class, () -> new Users(null));
        assertEquals("Email must not be null", exception.getMessage());
    }

    @Test
    public void testIdentityManagedUserHasNoPassword() {
        Users user = new Users("john.doe@mail.com");
        assertEquals(UserRole.USER, user.getRole());
    }

    @Test
    void should_create_user_linked_to_identity_account() {
        UUID identityUserId = UUID.randomUUID();
        Users user = new Users("john.doe@mail.com", identityUserId);

        assertEquals(identityUserId, user.getIdentityUserId());
        assertThrows(NullPointerException.class, () -> new Users("john.doe@mail.com", (UUID) null));
    }

    @Test
    void should_change_email_and_link_player_when_values_are_present() {
        Users user = new Users("old@mail.com");
        Players player = new Players("John", "Doe");

        user.changeEmail("new@mail.com");
        user.linkPlayer(player);

        assertEquals("new@mail.com", user.getEmail());
        assertEquals(player, user.getPlayer());
        assertThrows(NullPointerException.class, () -> user.changeEmail(null));
        assertThrows(NullPointerException.class, () -> user.linkPlayer(null));
    }

    @Test
    public void testConstructorWithPlayer() {
        Players player = new Players("John", "Doe");
        Users user = new Users("john.doe@mail.com", player);

        assertNotNull(user);
        assertEquals("john.doe@mail.com", user.getEmail());
        assertEquals(player, user.getPlayer());
    }
}
