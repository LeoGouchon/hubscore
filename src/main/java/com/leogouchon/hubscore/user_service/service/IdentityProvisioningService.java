package com.leogouchon.hubscore.user_service.service;

import com.leogouchon.hubscore.user_service.dto.IdentityUserProvisionRequestDTO;

public interface IdentityProvisioningService {
    void provision(String providedSecret, IdentityUserProvisionRequestDTO request);
}
