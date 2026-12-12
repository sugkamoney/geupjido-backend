package com.geupjido.match.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.geupjido.match.service.WorldcupSixtyRoundResult;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricState;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.PersonalityType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Strength;
import com.geupjido.match.service.WorldcupSixtyRoundResultService;

@Schema(description = "오늘 일반 월드컵 1~60판의 여섯 성향과 네 지표")
public record WorldcupSixtyRoundResultResponse(
	@Schema(description = "서버가 판단한 한국 날짜") LocalDate date,
	@Schema(description = "진행 판 수. 선택과 건너뛰기를 합쳐 60") int resultRounds,
	@Schema(description = "실제 선택한 판 수") int selectedRounds,
	@Schema(description = "건너뛴 판 수") int skippedRounds,
	@Schema(description = "근거 m이 1 이상인 유형 중 점수 1위. 모두 0이면 null", nullable = true)
	PersonalityType representativeType,
	@Schema(description = "대표 유형의 한글 이름. 대표 유형이 없으면 null", nullable = true)
	String representativeLabel,
	@Schema(description = "대표 유형의 n>=5, 지지율>=70%면 CLEAR, 아니면 EARLY. 유형이 없으면 null",
		nullable = true) Strength strength,
	@Schema(description = "결과 화면 안내 문구") String headline,
	@Schema(description = "대표 유형이 있을 때만 성향 이미지 저장 버튼 표시")
	boolean shareImageAvailable,
	@Schema(description = "정해진 순서의 여섯 유형별 근거와 점수") List<TypeScoreResponse> types,
	@Schema(description = "입지·신축·대단지·가치 순서의 네 지표") List<MetricResponse> metrics
) {
	public static WorldcupSixtyRoundResultResponse from(
		WorldcupSixtyRoundResultService.TodayResult today) {
		WorldcupSixtyRoundResult result = today.result();
		return new WorldcupSixtyRoundResultResponse(today.date(), 60,
			result.selectedRounds(), result.skippedRounds(), result.representativeType(),
			result.representativeType() == null ? null : result.representativeType().label(),
			result.strength(), result.headline(), result.shareImageAvailable(),
			result.types().stream().map(score -> new TypeScoreResponse(
				score.type(), score.type().label(), score.eligibleRounds(),
				score.supportingRounds(), score.score(), score.supportPercent())).toList(),
			result.metrics().stream().map(metric -> new MetricResponse(
				metric.metric(), metric.eligibleRounds(), metric.supportingRounds(),
				metric.minimumRounds(), metric.state(), metric.percent())).toList());
	}

	public record TypeScoreResponse(
		@Schema(description = "유형 코드") PersonalityType type,
		@Schema(description = "유형 한글 이름") String label,
		@Schema(description = "판별 조건을 만족한 대진 수 n") int eligibleRounds,
		@Schema(description = "그 유형을 지지하는 선택 수 m") int supportingRounds,
		@Schema(description = "(2m-n)/(n+5), 소수 넷째 자리 표시. 선별은 반올림 전 값 사용")
		BigDecimal score,
		@Schema(description = "m/n × 100. n=0이면 null", nullable = true)
		BigDecimal supportPercent
	) {
	}

	public record MetricResponse(
		@Schema(description = "지표 코드") MetricType metric,
		@Schema(description = "비교 가능한 선택 수 n") int eligibleRounds,
		@Schema(description = "지표 방향으로 선택한 수 m") int supportingRounds,
		@Schema(description = "숫자 표시 최소 비교 판 수") int minimumRounds,
		@Schema(description = "숫자 표시 가능 또는 비교 판 부족") MetricState state,
		@Schema(description = "m/n × 100. 비교 판 부족이면 null", nullable = true)
		BigDecimal percent
	) {
	}
}
