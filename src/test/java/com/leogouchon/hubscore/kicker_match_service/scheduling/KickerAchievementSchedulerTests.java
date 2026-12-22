package com.leogouchon.hubscore.kicker_match_service.scheduling;

import com.leogouchon.hubscore.kicker_match_service.service.KickerAchievementEvaluationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(OutputCaptureExtension.class)
class KickerAchievementSchedulerTests {
    private KickerAchievementEvaluationService evaluationService;
    private KickerAchievementScheduler scheduler;

    @BeforeEach
    void setUp() {
        evaluationService = mock(KickerAchievementEvaluationService.class);
        scheduler = new KickerAchievementScheduler(evaluationService);
    }

    @Test
    void should_catch_up_all_players_on_startup(CapturedOutput output) {
        scheduler.catchUpOnStartup();

        verify(evaluationService).evaluateAllPlayers();
        assertThat(output.getOut()).contains("Achievement catch-up finished");
    }

    @Test
    void should_log_and_swallow_failure_when_catch_up_fails(CapturedOutput output) {
        doThrow(new IllegalStateException("database unavailable")).when(evaluationService).evaluateAllPlayers();

        scheduler.catchUpOnStartup();

        assertThat(output.getOut())
                .contains("Achievement catch-up failed")
                .contains("database unavailable")
                .doesNotContain("Achievement catch-up finished");
    }

    @Test
    void should_evaluate_last_finished_season_podium_every_hour() {
        scheduler.awardLastFinishedSeasonPodium();

        verify(evaluationService).evaluateLastFinishedSeasonPodium();
    }

    @Test
    void should_log_and_swallow_failure_when_podium_evaluation_fails(CapturedOutput output) {
        doThrow(new IllegalStateException("database unavailable"))
                .when(evaluationService).evaluateLastFinishedSeasonPodium();

        scheduler.awardLastFinishedSeasonPodium();

        assertThat(output.getOut()).contains("Season podium evaluation failed").contains("database unavailable");
    }

    @Test
    void should_run_at_the_start_of_every_hour() {
        CronExpression cron = CronExpression.parse(KickerAchievementScheduler.HOURLY_CRON);

        LocalDateTime first = cron.next(LocalDateTime.of(2026, 3, 31, 23, 30));

        assertThat(first).isEqualTo(LocalDateTime.of(2026, 4, 1, 0, 0));
        assertThat(cron.next(first)).isEqualTo(LocalDateTime.of(2026, 4, 1, 1, 0));
    }
}
