package com.geupjido.match.api;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.geupjido.match.service.WorldcupSelectionMap;

@Schema(description = "익명 방문자의 전체 기간 권역 간 선택을 누적한 지도 통계")
public record WorldcupSelectionMapResponse(
	@Schema(description = "현재 지도에 표시되는 서비스 권역 전체. 비교가 없는 권역도 0회로 포함")
	List<Zone> zones
) {
	public static WorldcupSelectionMapResponse from(WorldcupSelectionMap map) {
		return new WorldcupSelectionMapResponse(map.zones().stream().map(zone ->
			new Zone(zone.zoneId(), zone.comparisonCount(), zone.selectionCount(),
				zone.selectionRatePercent(), zone.band(), zone.hasSelection())).toList());
	}

	public record Zone(
		@Schema(description = "기존 지도 API 권역 ID") String zoneId,
		@Schema(description = "다른 권역과 실제로 비교한 누적 판 수") long comparisonCount,
		@Schema(description = "해당 권역 단지를 선택한 누적 판 수") long selectionCount,
		@Schema(description = "선택 수 / 비교 수 × 100, 정수 반올림. 비교 0판이면 null",
			nullable = true) Integer selectionRatePercent,
		@Schema(description = "반올림 전 비율과 비교 판 수로 정한 지도 표시 단계")
		WorldcupSelectionMap.Band band,
		@Schema(description = "저표본 회색 권역에 표시할 선택 경험 점의 기준")
		boolean hasSelection
	) {
	}
}
