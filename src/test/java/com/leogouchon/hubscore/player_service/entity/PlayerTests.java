package com.leogouchon.hubscore.player_service.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlayerTests {

    @Test
    void testConstructor() {
        Players player = new Players("John", "Doe");

        assert player.getFirstname().equals("John");
        assert player.getLastname().equals("Doe");
    }

    @Test
    void should_keep_current_name_when_rename_value_is_null() {
        Players player = new Players("John", "Doe");

        player.rename(null, "Smith");
        assertThat(player.getFirstname()).isEqualTo("John");
        assertThat(player.getLastname()).isEqualTo("Smith");

        player.rename("Jack", null);
        assertThat(player.getFirstname()).isEqualTo("Jack");
        assertThat(player.getLastname()).isEqualTo("Smith");
    }
}
