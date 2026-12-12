package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

import com.geupjido.match.service.WorldcupThirtyRoundResult;
import com.geupjido.match.service.WorldcupThirtyRoundResultService;

@Schema(description = "오늘 일반 월드컵 1~30판의 초기 급지 순서 비교 결과")
public record WorldcupThirtyRoundResultResponse(
	@Schema(description = "서버가 판단한 한국 날짜")
	LocalDate date,
	@Schema(description = "결과 범위의 진행 판 수. 선택과 건너뛰기를 합쳐 30")
	int resultRounds,
	@Schema(description = "첫 30판에서 실제 선택한 판 수")
	int selectedRounds,
	@Schema(description = "첫 30판에서 건너뛴 판 수")
	int skippedRounds,
	@Schema(description = "서로 다른 권역·서로 다른 초기 급지에서 실제 선택한 판 수")
	int comparableRounds,
	@Schema(description = "초기 급지가 높은 쪽을 선택한 판 수")
	int alignedRounds,
	@Schema(description = "초기 급지가 낮은 쪽을 선택한 판 수")
	int differentRounds,
	@Schema(description = "같은 권역 대진이라 급지 비교에서 제외한 판 수")
	int sameZoneRounds,
	@Schema(description = "양쪽 초기 급지가 같아 제외한 판 수")
	int sameTierRounds,
	@Schema(description = "한쪽 이상 초기 급지가 없어 제외한 판 수")
	int missingInitialTierRounds,
	@Schema(description = "비교 가능 판의 표본 상태")
	WorldcupThirtyRoundResult.State state,
	@Schema(description = "10판 이상일 때만 제공하는 급지 순서 선택 경향", nullable = true)
	WorldcupThirtyRoundResult.Tendency tendency,
	@Schema(description = "같게 ÷ 비교 가능 판 × 100. 비교 가능 판이 10판 미만이면 null",
		nullable = true) BigDecimal alignedPercent,
	@Schema(description = "상태와 경향에 따른 화면 안내 문구")
	String headline
) {
	public static WorldcupThirtyRoundResultResponse from(
		WorldcupThirtyRoundResultService.TodayResult today) {
		WorldcupThirtyRoundResult result = today.result();
		return new WorldcupThirtyRoundResultResponse(today.date(), 30,
			result.selectedRounds(), result.skippedRounds(), result.comparableRounds(),
			result.alignedRounds(), result.differentRounds(), result.sameZoneRounds(),
			result.sameTierRounds(), result.missingInitialTierRounds(), result.state(),
			result.tendency(), result.alignedPercent(), result.headline());
	}
}
