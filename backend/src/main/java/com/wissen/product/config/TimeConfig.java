package com.wissen.product.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The app's time. Rooms are booked in the office's time, wherever the app runs. */
@Configuration
public class TimeConfig {

    public static final ZoneId OFFICE = ZoneId.of("Asia/Kolkata");

    /** Asked for by whoever needs the time now, so that a test can set it. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
