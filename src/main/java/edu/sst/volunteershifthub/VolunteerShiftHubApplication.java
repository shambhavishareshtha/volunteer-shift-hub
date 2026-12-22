package edu.sst.volunteershifthub;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VolunteerShiftHubApplication {
    public static void main(String[] args) {
        SpringApplication.run(VolunteerShiftHubApplication.class, args);
    }

    @Bean
    Clock applicationClock() {
        return Clock.tick(Clock.systemUTC(), ChronoUnit.MICROS.getDuration());
    }
}
