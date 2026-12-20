package com.leogouchon.hubscore.user_service.service.impl;

import com.leogouchon.hubscore.common.config.IdentityProvisioningProperties;
import com.leogouchon.hubscore.player_service.repository.PlayerRepository;
import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;
import com.leogouchon.hubscore.user_service.entity.Users;
import com.leogouchon.hubscore.user_service.exception.InvalidProvisioningSecretException;
import com.leogouchon.hubscore.user_service.repository.UserRepository;
import com.leogouchon.hubscore.user_service.service.IdentityProvisioningService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class IdentityProvisioningServiceDefault implements IdentityProvisioningService {
    private final UserRepository userRepository;
    private final PlayerRepository playerRepository;
    private final byte[] secret;

    public IdentityProvisioningServiceDefault(UserRepository userRepository, PlayerRepository playerRepository,
                                              IdentityProvisioningProperties properties) {
        this.userRepository = userRepository;
        this.playerRepository = playerRepository;
        this.secret = properties.provisioningSecret().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional
    public void provision(String providedSecret, IdentityUserProvisionRequestDTO request) {
        // constant-time comparison, so the response time does not reveal how much of the secret matched
        if (providedSecret == null || !MessageDigest.isEqual(secret, providedSecret.getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidProvisioningSecretException();
        }
        Users user = userRepository.findByIdentityUserId(request.identityUserId()).orElseGet(() -> {
            Users created = new Users(request.email());
            created.setIdentityUserId(request.identityUserId());
            return created;
        });
        user.setEmail(request.email());
        if (request.playerId() != null) playerRepository.findById(request.playerId()).ifPresent(player -> {
            if (request.firstName() != null) player.setFirstname(request.firstName());
            if (request.lastName() != null) player.setLastname(request.lastName());
            user.setPlayer(player);
        });
        userRepository.save(user);
    }
}
