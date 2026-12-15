package com.geupjido.match.service;

import java.util.Random;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.geupjido.match.repository.MatchCandidateRepository;

/** 격리 E2E 환경에서만 대진 난수 순서를 고정한다. */
@Configuration
@Profile("e2e")
public class E2eMatchGenerationConfig {

	@Bean
	Random e2eMatchRandom() {
		return new Random(246L);
	}

	@Bean
	MatchGenerationService matchGenerationService(MatchCandidateRepository repository,
		Random e2eMatchRandom) {
		return new MatchGenerationService(repository, e2eMatchRandom);
	}
}
