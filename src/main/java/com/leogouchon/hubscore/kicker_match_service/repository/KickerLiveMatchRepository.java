package com.leogouchon.hubscore.kicker_match_service.repository;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerLiveMatches;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KickerLiveMatchRepository extends JpaRepository<KickerLiveMatches, UUID> {
    boolean existsBySubmissionId(UUID submissionId);
}
