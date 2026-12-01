package com.agriirrig.moisture;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@SpringBootApplication
public class SoilMoistureServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SoilMoistureServiceApplication.class, args);
    }

    @Bean
    ThreadPoolTaskScheduler readingScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("moisture-simulation-");
        return scheduler;
    }
}
