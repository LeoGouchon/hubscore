package com.leogouchon.hubscore.user_service.exception;

public class InvalidProvisioningSecretException extends RuntimeException {
    public InvalidProvisioningSecretException() {
        super("Invalid provisioning secret");
    }
}
