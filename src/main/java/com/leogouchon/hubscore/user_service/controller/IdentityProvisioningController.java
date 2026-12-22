package com.leogouchon.hubscore.user_service.controller;

import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;
import com.leogouchon.hubscore.user_service.service.IdentityProvisioningService;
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

    // No @Valid and an optional header: the service checks the secret first (401), then validates the body (400).
    @PostMapping
    public void provision(@RequestHeader(name = "X-Identity-Provisioning-Secret", required = false) String provided,
                          @RequestBody IdentityUserProvisionRequestDTO request) {
        identityProvisioningService.provision(provided, request);
    }
}
