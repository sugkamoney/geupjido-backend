package com.geupjido.match.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.geupjido.match.model.WorldcupSelectionMapZoneCounts;
import com.geupjido.match.service.WorldcupSelectionMap.Band;

/** 권역별 누적 횟수를 지도 표시용 선택률과 단계로 바꾼다. */
@Component
public class WorldcupSelectionMapCalculator {

	public WorldcupSelectionMap calculate(List<WorldcupSelectionMapZoneCounts> counts) {
		Objects.requireNonNull(counts);
		return new WorldcupSelectionMap(counts.stream().map(this::zone).toList());
	}

	private WorldcupSelectionMap.Zone zone(WorldcupSelectionMapZoneCounts counts) {
		Objects.requireNonNull(counts);
		long compared = counts.comparisonCount();
		long selected = counts.selectionCount();
		if (compared < 0 || selected < 0 || selected > compared) {
			throw new IllegalStateException("내 선택 지도의 권역별 집계 수를 확인할 수 없습니다.");
		}
		if (compared == 0) {
			return new WorldcupSelectionMap.Zone(counts.zoneId(), 0, 0,
				null, Band.NO_COMPARISON, false);
		}
		int percent = BigDecimal.valueOf(selected).multiply(BigDecimal.valueOf(100))
			.divide(BigDecimal.valueOf(compared), 0, RoundingMode.HALF_UP).intValueExact();
		Band band;
		if (compared < 5) {
			band = Band.LOW_SAMPLE;
		} else if (BigDecimal.valueOf(selected).multiply(BigDecimal.TEN)
			.compareTo(BigDecimal.valueOf(compared).multiply(BigDecimal.valueOf(3))) < 0) {
			band = Band.BELOW_30;
		} else if (BigDecimal.valueOf(selected).multiply(BigDecimal.TEN)
			.compareTo(BigDecimal.valueOf(compared).multiply(BigDecimal.valueOf(7))) < 0) {
			band = Band.FROM_30_TO_BELOW_70;
		} else {
			band = Band.AT_LEAST_70;
		}
		return new WorldcupSelectionMap.Zone(counts.zoneId(), compared, selected,
			percent, band, selected > 0);
	}
}
