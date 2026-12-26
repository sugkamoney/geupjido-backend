package com.geupjido.match.model;

import java.time.Instant;

/** 일반 월드컵에서 실제로 선택한 한 판과 저장된 카드의 표시 정보. */
public record WorldcupPersonalChoice(
	Instant selectedAt,
	MatchType matchType,
	Candidate left,
	Candidate right,
	String selectedComplexId
) {
	public record Candidate(String complexId, String name, String zoneId, String zoneName, String cityName) {
	}

	public WorldcupPairKey pair() {
		return WorldcupPairKey.of(left.complexId(), right.complexId());
	}
}
