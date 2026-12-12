package com.geupjido.match.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.Matchup;
import com.geupjido.match.model.WorldcupResultInputRound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorldcupThirtyRoundCalculatorTest {

	private final WorldcupThirtyRoundCalculator calculator = new WorldcupThirtyRoundCalculator();

	@Test
	void 현재_공개_급지가_아닌_저장된_초기_급지로_판정하고_70퍼센트는_같은_쪽이다() {
		WorldcupThirtyRoundResult result = calculator.calculate(thirtyRounds(7, 3));

		assertThat(result.state()).isEqualTo(WorldcupThirtyRoundResult.State.READY);
		assertThat(result.tendency()).isEqualTo(WorldcupThirtyRoundResult.Tendency.ALIGNED);
		assertThat(result.selectedRounds()).isEqualTo(10);
		assertThat(result.skippedRounds()).isEqualTo(20);
		assertThat(result.comparableRounds()).isEqualTo(10);
		assertThat(result.alignedRounds()).isEqualTo(7);
		assertThat(result.differentRounds()).isEqualTo(3);
		assertThat(result.alignedPercent()).isEqualByComparingTo("70.0");
		assertThat(result.headline()).isEqualTo("이번에는 급지 순서와 같은 쪽을 주로 골랐어요");
	}

	@Test
	void 정확히_30퍼센트는_다른_쪽이고_그_사이는_두_쪽을_모두_고른다() {
		WorldcupThirtyRoundResult boundary = calculator.calculate(thirtyRounds(3, 7));
		WorldcupThirtyRoundResult middle = calculator.calculate(thirtyRounds(5, 5));

		assertThat(boundary.tendency()).isEqualTo(WorldcupThirtyRoundResult.Tendency.DIFFERENT);
		assertThat(boundary.alignedPercent()).isEqualByComparingTo("30.0");
		assertThat(boundary.headline()).isEqualTo("이번에는 다른 쪽을 주로 골랐어요");
		assertThat(middle.tendency()).isEqualTo(WorldcupThirtyRoundResult.Tendency.MIXED);
		assertThat(middle.headline()).isEqualTo("이번에는 같은 쪽도, 다른 쪽도 골랐어요");
	}

	@Test
	void 비교_가능_판이_아홉_개면_비율과_성향_머리말을_표시하지_않는다() {
		WorldcupThirtyRoundResult result = calculator.calculate(thirtyRounds(9, 0));

		assertThat(result.state()).isEqualTo(WorldcupThirtyRoundResult.State.INSUFFICIENT);
		assertThat(result.comparableRounds()).isEqualTo(9);
		assertThat(result.alignedPercent()).isNull();
		assertThat(result.tendency()).isNull();
		assertThat(result.headline()).isEqualTo("아직 선택 성향을 말하기에는 비교한 판이 적어요");
	}

	@Test
	void 오른쪽_초기_급지가_더_높다면_오른쪽_선택을_같게_센다() {
		List<WorldcupResultInputRound> rounds = new ArrayList<>(thirtyRounds(0, 0));
		rounds.set(0, round(1, MatchType.CROSS_ZONE, "3.0", "1.0", "B"));

		WorldcupThirtyRoundResult result = calculator.calculate(rounds);

		assertThat(result.state()).isEqualTo(WorldcupThirtyRoundResult.State.INSUFFICIENT);
		assertThat(result.alignedRounds()).isEqualTo(1);
		assertThat(result.differentRounds()).isZero();
		assertThat(result.comparableRounds()).isEqualTo(1);
	}

	@Test
	void 첫_서른_판이_연속되지_않으면_잘못된_입력을_거절한다() {
		List<WorldcupResultInputRound> rounds = new ArrayList<>(thirtyRounds(0, 0));
		rounds.set(0, round(2, MatchType.CROSS_ZONE, "1.0", "3.0", null));

		assertThatThrownBy(() -> calculator.calculate(rounds))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void 모두_넘김과_선택은_했지만_비교할_판이_없는_경우를_구별한다() {
		List<WorldcupResultInputRound> skipped = new ArrayList<>();
		for (int number = 1; number <= 30; number++) {
			skipped.add(round(number, MatchType.CROSS_ZONE, "1.0", "3.0", null));
		}
		WorldcupThirtyRoundResult allSkipped = calculator.calculate(skipped);
		assertThat(allSkipped.state()).isEqualTo(WorldcupThirtyRoundResult.State.ALL_SKIPPED);
		assertThat(allSkipped.selectedRounds()).isZero();
		assertThat(allSkipped.skippedRounds()).isEqualTo(30);
		assertThat(allSkipped.alignedPercent()).isNull();

		List<WorldcupResultInputRound> incomparable = new ArrayList<>();
		incomparable.add(round(1, MatchType.WITHIN_ZONE, "1.0", "3.0", "A"));
		incomparable.add(round(2, MatchType.CROSS_ZONE, "2.0", "2.0", "A"));
		incomparable.add(round(3, MatchType.CROSS_ZONE, null, "3.0", "A"));
		for (int number = 4; number <= 30; number++) {
			incomparable.add(round(number, MatchType.CROSS_ZONE, "1.0", "3.0", null));
		}
		WorldcupThirtyRoundResult noComparable = calculator.calculate(incomparable);
		assertThat(noComparable.state()).isEqualTo(WorldcupThirtyRoundResult.State.NO_COMPARABLE);
		assertThat(noComparable.selectedRounds()).isEqualTo(3);
		assertThat(noComparable.skippedRounds()).isEqualTo(27);
		assertThat(noComparable.comparableRounds()).isZero();
		assertThat(noComparable.sameZoneRounds()).isEqualTo(1);
		assertThat(noComparable.sameTierRounds()).isEqualTo(1);
		assertThat(noComparable.missingInitialTierRounds()).isEqualTo(1);
		assertThat(noComparable.alignedPercent()).isNull();
	}

	private static List<WorldcupResultInputRound> thirtyRounds(int aligned, int different) {
		List<WorldcupResultInputRound> rounds = new ArrayList<>();
		for (int number = 1; number <= aligned; number++) {
			rounds.add(round(number, MatchType.CROSS_ZONE, "1.0", "3.0", "A"));
		}
		for (int number = aligned + 1; number <= aligned + different; number++) {
			rounds.add(round(number, MatchType.CROSS_ZONE, "1.0", "3.0", "B"));
		}
		for (int number = aligned + different + 1; number <= 30; number++) {
			rounds.add(round(number, MatchType.CROSS_ZONE, "1.0", "3.0", null));
		}
		return rounds;
	}

	private static WorldcupResultInputRound round(int number, MatchType type,
		String leftTier, String rightTier, String selectedComplexId) {
		String rightZone = type == MatchType.WITHIN_ZONE ? "zone-a" : "zone-b";
		Matchup matchup = new Matchup(type,
			card("A", "zone-a", "4.0", leftTier),
			card("B", rightZone, "1.0", rightTier));
		WorldcupResultInputRound.Decision decision = selectedComplexId == null
			? WorldcupResultInputRound.Decision.SKIPPED
			: WorldcupResultInputRound.Decision.SELECTED;
		return new WorldcupResultInputRound(number, (number - 1) / 10 + 1,
			(number - 1) % 10 + 1, matchup, decision, selectedComplexId,
			Instant.parse("2026-12-12T00:00:00Z"));
	}

	private static MatchCard card(String id, String zoneId, String currentTier,
		String initialTier) {
		return new MatchCard(id, id, "서울", zoneId, new BigDecimal(currentTier),
			1000, 2020, new MatchCard.RepresentativeSale(new BigDecimal("84.0"),
				100000, LocalDate.of(2026, 12, 1)), zoneId, "seoul",
			initialTier == null ? null : new BigDecimal(initialTier));
	}
}
