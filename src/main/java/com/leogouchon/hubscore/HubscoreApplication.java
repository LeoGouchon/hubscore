package com.leogouchon.hubscore;

import com.leogouchon.hubscore.common.config.CorsProperties;
import com.leogouchon.hubscore.common.config.IdentityProvisioningProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.leogouchon.hubscore")
@EnableConfigurationProperties({CorsProperties.class, IdentityProvisioningProperties.class})
@EnableScheduling
public class HubscoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(HubscoreApplication.class, args);
    }
}
