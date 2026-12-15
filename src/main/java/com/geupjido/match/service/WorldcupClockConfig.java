package com.geupjido.match.service;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!e2e")
public class WorldcupClockConfig {

	@Bean
	public Clock worldcupClock() {
		return Clock.systemUTC();
	}
}
