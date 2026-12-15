package com.geupjido.map.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

/** 일반 환경은 실제 예약 작업이 켜졌을 때만 다음 시각을 안내한다. */
@Component
@Profile("!e2e")
public class CronNextScheduledAtProvider implements NextScheduledAtProvider {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final Clock clock;
	private final boolean scheduleEnabled;
	private final CronExpression schedule;

	public CronNextScheduledAtProvider(Clock clock,
		@Value("${app.worldcup-rating.schedule-enabled:false}") boolean scheduleEnabled,
		@Value("${app.worldcup-rating.schedule-cron:0 0 */3 * * *}") String cron) {
		this.clock = clock;
		this.scheduleEnabled = scheduleEnabled;
		this.schedule = CronExpression.parse(cron);
	}

	@Override
	public Instant nextScheduledAt() {
		if (!scheduleEnabled) {
			return null;
		}
		var next = schedule.next(clock.instant().atZone(SEOUL).toLocalDateTime());
		return next == null ? null : next.atZone(SEOUL).toInstant();
	}
}
