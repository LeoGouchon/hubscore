package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatchWinChances;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface KickerMatchWinChanceRepository
        extends JpaRepository<KickerMatchWinChances, UUID>, KickerMatchWinChanceRepositoryCustom {
}
