package com.palm.portfolio.service;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {
    /** Real UTC time unless a demonstration shifts it ({@link DemoClock}). */
    @Bean
    public DemoClock clock() {
        return new DemoClock(Clock.systemUTC());
    }
}
