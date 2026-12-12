package com.geupjido.match.service;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.geupjido.match.model.WorldcupSelectionMapZoneCounts;
import com.geupjido.match.service.WorldcupSelectionMap.Band;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorldcupSelectionMapCalculatorTest {

	private final WorldcupSelectionMapCalculator calculator = new WorldcupSelectionMapCalculator();

	@Test
	void 비교_0판과_1판부터_4판까지는_회색_단계를_구분한다() {
		WorldcupSelectionMap result = calculator.calculate(List.of(
			counts("none", 0, 0), counts("one", 1, 1),
			counts("four", 4, 0), counts("five", 5, 0)));

		assertThat(result.zones()).extracting(WorldcupSelectionMap.Zone::band)
			.containsExactly(Band.NO_COMPARISON, Band.LOW_SAMPLE,
				Band.LOW_SAMPLE, Band.BELOW_30);
		assertThat(result.zones().get(0).selectionRatePercent()).isNull();
		assertThat(result.zones().get(0).hasSelection()).isFalse();
		assertThat(result.zones().get(1).selectionRatePercent()).isEqualTo(100);
		assertThat(result.zones().get(1).hasSelection()).isTrue();
		assertThat(result.zones().get(2).selectionRatePercent()).isZero();
		assertThat(result.zones().get(2).hasSelection()).isFalse();
		assertThat(result.zones().get(3).selectionRatePercent()).isZero();
	}

	@Test
	void 정확히_30퍼센트와_70퍼센트는_각각_상위_구간이다() {
		WorldcupSelectionMap result = calculator.calculate(List.of(
			counts("below", 10, 2), counts("thirty", 10, 3),
			counts("middle", 10, 6), counts("seventy", 10, 7)));

		assertThat(result.zones()).extracting(WorldcupSelectionMap.Zone::band)
			.containsExactly(Band.BELOW_30, Band.FROM_30_TO_BELOW_70,
				Band.FROM_30_TO_BELOW_70, Band.AT_LEAST_70);
	}

	@Test
	void 경계_판정은_반올림한_화면_숫자가_아닌_실제_판수로_한다() {
		WorldcupSelectionMap result = calculator.calculate(List.of(
			counts("rounded-thirty", 44, 13),
			counts("rounded-seventy", 43, 30)));

		assertThat(result.zones().get(0).selectionRatePercent()).isEqualTo(30);
		assertThat(result.zones().get(0).band()).isEqualTo(Band.BELOW_30);
		assertThat(result.zones().get(1).selectionRatePercent()).isEqualTo(70);
		assertThat(result.zones().get(1).band()).isEqualTo(Band.FROM_30_TO_BELOW_70);
	}

	@Test
	void 선택_수가_비교_수보다_크면_잘못된_집계로_거절한다() {
		assertThatThrownBy(() -> calculator.calculate(List.of(counts("invalid", 2, 3))))
			.isInstanceOf(IllegalStateException.class);
	}

	private static WorldcupSelectionMapZoneCounts counts(String zoneId, long compared,
		long selected) {
		return new WorldcupSelectionMapZoneCounts(zoneId, compared, selected);
	}
}
