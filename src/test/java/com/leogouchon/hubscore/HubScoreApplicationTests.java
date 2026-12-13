package com.leogouchon.hubscore;

import com.leogouchon.hubscore.kicker_match_service.scheduling.KickerAchievementScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.config.location=classpath:/application-test.yml",
})
@ActiveProfiles("test")
class HubscoreApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
    }

    @Test
    void should_not_register_achievement_scheduler_in_test_profile() {
        assertThat(context.getBeanNamesForType(KickerAchievementScheduler.class)).isEmpty();
    }

}
