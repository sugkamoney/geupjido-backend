package com.geupjido.match.service;

import java.math.BigDecimal;

/** 오늘 1~30판의 초기 급지 순서 비교 결과. */
public record WorldcupThirtyRoundResult(
	int selectedRounds,
	int skippedRounds,
	int comparableRounds,
	int alignedRounds,
	int differentRounds,
	int sameZoneRounds,
	int sameTierRounds,
	int missingInitialTierRounds,
	State state,
	Tendency tendency,
	BigDecimal alignedPercent,
	String headline
) {
	public enum State {
		READY, INSUFFICIENT, ALL_SKIPPED, NO_COMPARABLE
	}

	public enum Tendency {
		ALIGNED, MIXED, DIFFERENT
	}
}
