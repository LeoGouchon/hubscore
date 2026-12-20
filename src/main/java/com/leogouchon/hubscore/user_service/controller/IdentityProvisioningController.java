package com.leogouchon.hubscore.user_service.controller;

import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;
import com.leogouchon.hubscore.user_service.service.IdentityProvisioningService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/identity-users")
public class IdentityProvisioningController {
    private final IdentityProvisioningService identityProvisioningService;

    public IdentityProvisioningController(IdentityProvisioningService identityProvisioningService) {
        this.identityProvisioningService = identityProvisioningService;
    }

    @PostMapping
    public void provision(@RequestHeader("X-Identity-Provisioning-Secret") String provided,
                          @Valid @RequestBody IdentityUserProvisionRequestDTO request) {
        identityProvisioningService.provision(provided, request);
    }
}
