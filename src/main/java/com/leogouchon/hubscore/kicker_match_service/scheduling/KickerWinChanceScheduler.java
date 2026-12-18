package com.leogouchon.hubscore.kicker_match_service.scheduling;

import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Recalculates the win chance of every match at startup, so that none is missing after a deployment. A failure is
 * logged and keeps the previous values; it never stops the application.
 */
@Slf4j
@Component
// Never in the tests that start the application: they control their own data and recalculations.
@Profile("!test")
public class KickerWinChanceScheduler {
    private final KickerEloRecalculationService eloRecalculationService;

    public KickerWinChanceScheduler(KickerEloRecalculationService eloRecalculationService) {
        this.eloRecalculationService = eloRecalculationService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recalculateOnStartup() {
        try {
            eloRecalculationService.recalculateWinChances();
            log.info("Win chance recalculation finished");
        } catch (RuntimeException e) {
            log.error("Win chance recalculation failed", e);
        }
    }
}
