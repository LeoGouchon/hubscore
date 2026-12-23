package com.leogouchon.hubscore.kicker_match_service.entity;

public enum KickerTeam {
    A,
    B;

    public KickerTeam opponent() {
        return this == A ? B : A;
    }
}
