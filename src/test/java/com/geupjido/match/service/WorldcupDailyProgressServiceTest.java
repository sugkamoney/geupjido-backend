package com.geupjido.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.geupjido.match.repository.WorldcupGameRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorldcupDailyProgressServiceTest {

	@Test
	void 한국_자정에_진행_날짜와_집계_범위가_함께_바뀐다() {
		WorldcupGameRepository repository = mock(WorldcupGameRepository.class);
		UUID anonymousId = UUID.randomUUID();
		Instant oldStart = Instant.parse("2026-11-03T15:00:00Z");
		Instant midnight = Instant.parse("2026-11-04T15:00:00Z");
		Instant nextMidnight = Instant.parse("2026-11-05T15:00:00Z");
		when(repository.countCompletedRounds(anonymousId, oldStart, midnight)).thenReturn(10L);

		WorldcupDailyProgress before = serviceAt(repository, midnight.minusNanos(1))
			.get(anonymousId);
		assertThat(before.date()).isEqualTo(LocalDate.of(2026, 11, 4));
		assertThat(before.completedRounds()).isEqualTo(10);
		assertThat(before.nextMilestone()).isEqualTo(30);
		verify(repository).countCompletedRounds(anonymousId, oldStart, midnight);

		WorldcupDailyProgress after = serviceAt(repository, midnight).get(anonymousId);
		assertThat(after.date()).isEqualTo(LocalDate.of(2026, 11, 5));
		assertThat(after.completedRounds()).isZero();
		assertThat(after.remainingRounds()).isEqualTo(60);
		assertThat(after.nextMilestone()).isEqualTo(30);
		verify(repository).countCompletedRounds(anonymousId, midnight, nextMidnight);
	}

	private WorldcupDailyProgressService serviceAt(WorldcupGameRepository repository,
		Instant instant) {
		WorldcupDailyGameLimit limit = new WorldcupDailyGameLimit(repository,
			Clock.fixed(instant, ZoneOffset.UTC));
		return new WorldcupDailyProgressService(repository, limit);
	}
}
