package com.geupjido.match.service;

import java.time.Instant;
import java.time.LocalDate;

/** 내 기록 화면을 열 때 사용하는 개인 진행 요약. */
public record WorldcupMyRecord(
	String displayName, String displayNumber, long totalCompletedRounds,
	WorldcupDailyProgress today, Instant nextScheduledAt, LocalDate latestSixtyRoundResultDate
) {
}
