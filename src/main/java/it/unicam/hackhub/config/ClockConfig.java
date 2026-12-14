package it.unicam.hackhub.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Single source of "now" for the application. Business rules depend on dates (registration window,
 * event start and end), so time is injected instead of read with {@code LocalDateTime.now()};
 * tests can replace this bean with a controllable clock.
 */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
