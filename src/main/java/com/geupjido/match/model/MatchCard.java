package com.geupjido.match.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/** 월드컵 카드에 표시할 단지 정보. */
public record MatchCard(
	String complexId,
	String name,
	String cityName,
	String zoneName,
	@Schema(description = "게임 생성 당시의 현재 공개 급지") BigDecimal zoneTier,
	int households,
	int approvalYear,
	RepresentativeSale representativeSale,
	@Schema(description = "게임 생성 당시 권역 ID. 이전 형식의 게임에서는 null", nullable = true)
	String zoneId,
	@Schema(description = "게임 생성 당시 광역 지역 코드. 이전 형식의 게임에서는 null", nullable = true)
	String regionCode,
	@Schema(description = "서비스의 초기 편집 급지. 이전 형식의 게임에서는 null", nullable = true)
	BigDecimal initialTier
) {
	public record RepresentativeSale(
		BigDecimal exclusiveAreaSquareMeters,
		int priceTenThousandWon,
		LocalDate contractDate
	) {
	}

	public static MatchCard from(MatchComplexCandidate candidate) {
		return new MatchCard(
			candidate.complexId(),
			candidate.name(),
			candidate.cityName(),
			candidate.zoneName(),
			candidate.zoneTier(),
			candidate.households(),
			candidate.approvalDate().getYear(),
			new RepresentativeSale(
				candidate.representativeArea(),
				candidate.priceTenThousandWon(),
				candidate.lastDealDate()
			),
			candidate.zoneId(),
			candidate.regionCode(),
			candidate.initialTier()
		);
	}
}
