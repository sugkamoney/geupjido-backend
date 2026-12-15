package com.geupjido.match.e2e.service;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.geupjido.map.service.NextScheduledAtProvider;

/** E2E에서는 예약 배치를 실행하지 않고 공개 시각만 제어한다. */
@Component
@Profile("e2e")
public class E2eNextScheduledAtProvider implements NextScheduledAtProvider {

	private final AtomicReference<Instant> next = new AtomicReference<>();

	@Override
	public Instant nextScheduledAt() {
		return next.get();
	}

	public void set(Instant instant) {
		next.set(instant);
	}

	public void reset() {
		next.set(null);
	}
}
