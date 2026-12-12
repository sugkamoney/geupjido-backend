package com.geupjido.match.service;

import java.util.List;

/** 첫 선택부터 지난 날짜까지 누적한 개인 권역 선택 지도. */
public record WorldcupSelectionMap(List<Zone> zones) {

	public enum Band {
		NO_COMPARISON,
		LOW_SAMPLE,
		BELOW_30,
		FROM_30_TO_BELOW_70,
		AT_LEAST_70
	}

	public record Zone(
		String zoneId,
		long comparisonCount,
		long selectionCount,
		Integer selectionRatePercent,
		Band band,
		boolean hasSelection
	) {
	}
}
