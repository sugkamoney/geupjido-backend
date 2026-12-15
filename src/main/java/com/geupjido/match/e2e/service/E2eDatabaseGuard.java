package com.geupjido.match.e2e.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.geupjido.match.e2e.repository.E2eControlRepository;

/** 프로필이 잘못 켜져도 전용 DB 이외에서는 API 서버를 시작하지 않는다. */
@Component
@Profile("e2e")
public class E2eDatabaseGuard implements ApplicationRunner {

	private final E2eControlRepository repository;

	public E2eDatabaseGuard(E2eControlRepository repository) {
		this.repository = repository;
	}

	@Override
	public void run(ApplicationArguments args) {
		repository.requireIsolatedDatabase();
	}
}
