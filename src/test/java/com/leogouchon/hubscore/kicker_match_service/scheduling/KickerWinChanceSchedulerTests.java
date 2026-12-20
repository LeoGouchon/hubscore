package com.leogouchon.hubscore.kicker_match_service.scheduling;

import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(OutputCaptureExtension.class)
class KickerWinChanceSchedulerTests {
    private KickerEloRecalculationService eloRecalculationService;
    private KickerWinChanceScheduler scheduler;

    @BeforeEach
    void setUp() {
        eloRecalculationService = mock(KickerEloRecalculationService.class);
        scheduler = new KickerWinChanceScheduler(eloRecalculationService);
    }

    @Test
    void should_recalculate_win_chances_on_startup(CapturedOutput output) {
        scheduler.recalculateOnStartup();

        verify(eloRecalculationService).recalculateWinChances();
        assertThat(output.getOut()).contains("Win chance recalculation finished");
    }

    @Test
    void should_log_and_swallow_failure_when_startup_recalculation_fails(CapturedOutput output) {
        doThrow(new IllegalStateException("database unavailable")).when(eloRecalculationService).recalculateWinChances();

        scheduler.recalculateOnStartup();

        assertThat(output.getOut())
                .contains("Win chance recalculation failed")
                .contains("database unavailable")
                .doesNotContain("Win chance recalculation finished");
    }
}
