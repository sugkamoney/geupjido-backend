package com.geupjido.match.e2e.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 전용 E2E 인스턴스의 서버 시각. 재시작과 초기화의 시작값을 고정한다. */
@Component
@Profile("e2e")
public final class E2eClock extends Clock {

	public static final Instant INITIAL = Instant.parse("2026-12-15T03:00:00Z");

	private final AtomicReference<Instant> current;
	private final ZoneId zone;

	public E2eClock() {
		this(new AtomicReference<>(INITIAL), ZoneOffset.UTC);
	}

	private E2eClock(AtomicReference<Instant> current, ZoneId zone) {
		this.current = current;
		this.zone = zone;
	}

	public void set(Instant instant) {
		current.set(Objects.requireNonNull(instant, "E2E 시각이 필요합니다."));
	}

	public void reset() {
		current.set(INITIAL);
	}

	@Override
	public ZoneId getZone() {
		return zone;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return new E2eClock(current, Objects.requireNonNull(zone));
	}

	@Override
	public Instant instant() {
		return current.get();
	}
}
