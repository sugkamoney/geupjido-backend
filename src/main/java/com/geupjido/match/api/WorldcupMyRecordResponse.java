package com.geupjido.match.api;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

import com.geupjido.match.service.WorldcupMyRecord;

@Schema(description = "일반 월드컵 내 기록 화면의 요약")
public record WorldcupMyRecordResponse(
	@Schema(description = "익명 방문자 표시 이름. 유효한 쿠키가 없으면 null", nullable = true)
	String displayName,
	@Schema(description = "같은 방문자에게 동일한 네 자리 표시 번호. 방문자 간 중복 가능",
		example = "0234", nullable = true)
	String displayNumber,
	@Schema(description = "모든 날짜의 일반 월드컵 선택·넘김 확정 판 수")
	long totalCompletedRounds,
	@Schema(description = "한국 날짜 기준 오늘 확정한 일반 월드컵 판 수")
	int todayCompletedRounds,
	@Schema(description = "오늘 일반 월드컵에서 남은 판 수")
	int todayRemainingRounds,
	@Schema(description = "다음 민심 급지 반영 예정 시각. 예약이 꺼져 있으면 null", nullable = true)
	Instant nextScheduledAt,
	@Schema(description = "가장 최근에 일반 월드컵 60판을 완료한 한국 날짜. 완료 이력이 없으면 null",
		nullable = true)
	LocalDate latestSixtyRoundResultDate
) {
	public static WorldcupMyRecordResponse from(WorldcupMyRecord summary) {
		return new WorldcupMyRecordResponse(summary.displayName(), summary.displayNumber(),
			summary.totalCompletedRounds(), summary.today().completedRounds(), summary.today().remainingRounds(),
			summary.nextScheduledAt(), summary.latestSixtyRoundResultDate());
	}
}
