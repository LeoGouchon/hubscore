package com.leogouchon.hubscore.player_service.exception;

public class PlayerInUseException extends RuntimeException {
    public PlayerInUseException(Throwable cause) {
        super("Player has matches or a linked account and cannot be deleted", cause);
    }
}
