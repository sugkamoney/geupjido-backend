package com.geupjido.match.model;

/** 한 방문자가 권역 간 일반 월드컵에서 실제 선택한 누적 횟수. */
public record WorldcupSelectionMapZoneCounts(
	String zoneId,
	long comparisonCount,
	long selectionCount
) {
}
