package com.leogouchon.hubscore.user_service.entity;

import com.leogouchon.hubscore.player_service.entity.Players;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Objects;
import java.util.UUID;

@Getter
@Setter
@Entity
public class Users {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "UUID", updatable = false, nullable = false)
    private UUID id;
    @Column(unique = true, nullable = false)
    private String email;
    @Column(name = "identity_user_id", unique = true)
    private UUID identityUserId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserRole role = UserRole.USER;
    @OneToOne
    @JoinColumn(name = "players_id", unique = true)
    private Players player;

    @Deprecated
    protected Users() {
    }

    public Users(String email) {
        this.email = Objects.requireNonNull(email, "Email must not be null");
    }

    public Users(String email, Players player) {
        this(email);
        this.player = player;
    }

    // A user created from an identity server account.
    public Users(String email, UUID identityUserId) {
        this(email);
        this.identityUserId = Objects.requireNonNull(identityUserId, "Identity user id must not be null");
    }

    public void changeEmail(String email) {
        this.email = Objects.requireNonNull(email, "Email must not be null");
    }

    public void linkPlayer(Players player) {
        this.player = Objects.requireNonNull(player, "Player must not be null");
    }

    public UserRole effectiveRole() {
        return role == null ? UserRole.USER : role;
    }

    @Override
    public String toString() {
        return "Users{" + "id=" + id + ", email='" + email + '\'' + ", role=" + role + ", player=" + (player == null ? "null" : player.getId()) + '}';
    }
}
