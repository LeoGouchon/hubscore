package com.leogouchon.hubscore.kicker_match_service.scheduling;

import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementEvaluationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Achievement evaluations that no request triggers: the catch-up at startup and the podium of a season that ends.
 * A failure is logged and repaired by the next run; it never stops the application.
 */
@Slf4j
@Component
// Never in the tests that start the application: they control their own data and evaluations.
@Profile("!test")
public class KickerAchievementScheduler {
    public static final String HOURLY_CRON = "0 0 * * * *";

    private final KickerAchievementEvaluationService evaluationService;

    public KickerAchievementScheduler(KickerAchievementEvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        try {
            evaluationService.evaluateAllPlayers();
            log.info("Achievement catch-up finished");
        } catch (RuntimeException e) {
            log.error("Achievement catch-up failed", e);
        }
    }

    // Hourly whatever the time zone: the end of a season is judged by KickerSeason.
    @Scheduled(cron = HOURLY_CRON)
    public void awardLastFinishedSeasonPodium() {
        try {
            evaluationService.evaluateLastFinishedSeasonPodium();
        } catch (RuntimeException e) {
            log.error("Season podium evaluation failed", e);
        }
    }
}
