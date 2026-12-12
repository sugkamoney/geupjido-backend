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
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricState;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.PersonalityType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Strength;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorldcupSixtyRoundCalculatorTest {

	private final WorldcupSixtyRoundCalculator calculator = new WorldcupSixtyRoundCalculator();

	@Test
	void 한_판이_같은_권역의_세_유형과_지표를_각각_지지할_수_있다() {
		MatchCard left = card("A", "seoul", "2.0", 2020, 1500, 100, "50");
		MatchCard right = card("B", "seoul", "2.0", 2010, 500, 240, "100");
		WorldcupSixtyRoundResult result = calculator.calculate(
			withFirst(round(1, MatchType.WITHIN_ZONE, left, right, "A")));

		assertThat(type(result, PersonalityType.NEW_BUILD).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.NEW_BUILD).supportingRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LARGE_COMPLEX).supportingRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.HIDDEN_VALUE).supportingRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LOCATION).eligibleRounds()).isZero();
		assertThat(result.representativeType()).isEqualTo(PersonalityType.NEW_BUILD);
		assertThat(result.strength()).isEqualTo(Strength.EARLY);
		assertThat(result.shareImageAvailable()).isTrue();
		assertThat(metric(result, MetricType.NEW_BUILD).state()).isEqualTo(MetricState.INSUFFICIENT);
		assertThat(metric(result, MetricType.NEW_BUILD).percent()).isNull();
		assertThat(metric(result, MetricType.VALUE).eligibleRounds()).isEqualTo(1);
	}

	@Test
	void 입지_근본파와_지역_유형은_다른_권역간_판에서_각자_계산한다() {
		MatchCard high = card("A", "seoul", "1.0", 2000, 500, 120, "50");
		MatchCard low = card("B", "gyeonggi", "3.0", 2010, 1000, 100, "50");
		WorldcupSixtyRoundResult result = calculator.calculate(
			withFirst(round(1, MatchType.CROSS_ZONE, high, low, "A")));

		assertThat(type(result, PersonalityType.LOCATION).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LOCATION).supportingRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.SEOUL).supportingRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.METRO_AREA).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.METRO_AREA).supportingRounds()).isZero();
		assertThat(metric(result, MetricType.LOCATION).supportingRounds()).isEqualTo(1);
		assertThat(result.representativeType()).isEqualTo(PersonalityType.LOCATION);
	}

	@Test
	void 서울과_경기인천_대진에서_경기인천_선택도_독립적인_유형_근거다() {
		MatchCard seoul = card("A", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard metro = card("B", "incheon", "2.0", 2020, 1000, 100, "50");
		WorldcupSixtyRoundResult result = calculator.calculate(
			withFirst(round(1, MatchType.CROSS_ZONE, seoul, metro, "B")));

		assertThat(type(result, PersonalityType.SEOUL).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.SEOUL).supportingRounds()).isZero();
		assertThat(type(result, PersonalityType.METRO_AREA).supportingRounds()).isEqualTo(1);
		assertThat(result.representativeType()).isEqualTo(PersonalityType.METRO_AREA);
	}

	@Test
	void 높은_초기_급지의_가격만_20퍼센트_비싸도_입지_근본파_판별_대진이다() {
		MatchCard high = card("A", "seoul", "1.0", 2020, 1000, 240, "100");
		MatchCard low = card("B", "seoul", "3.0", 2020, 1000, 100, "50");
		WorldcupSixtyRoundResult result = calculator.calculate(
			withFirst(round(1, MatchType.CROSS_ZONE, high, low, "A")));

		assertThat(type(result, PersonalityType.LOCATION).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LOCATION).supportingRounds()).isEqualTo(1);
		assertThat(metric(result, MetricType.LOCATION).eligibleRounds()).isEqualTo(1);
	}

	@Test
	void 가격_차이는_저렴한_쪽의_제곱미터당_가격을_분모로_정확히_20퍼센트부터_센다() {
		MatchCard cheap = card("A", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard boundary = card("B", "seoul", "2.0", 2020, 1000, 240, "100");
		MatchCard below = card("C", "seoul", "2.0", 2020, 1000, 239, "100");
		List<WorldcupResultInputRound> rounds = skippedRounds();
		rounds.set(0, round(1, MatchType.WITHIN_ZONE, cheap, boundary, "A"));
		rounds.set(1, round(2, MatchType.WITHIN_ZONE, cheap, below, "A"));

		WorldcupSixtyRoundResult result = calculator.calculate(rounds);

		assertThat(type(result, PersonalityType.HIDDEN_VALUE).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.HIDDEN_VALUE).supportingRounds()).isEqualTo(1);
		assertThat(metric(result, MetricType.VALUE).eligibleRounds()).isEqualTo(1);
	}

	@Test
	void 가격이나_면적_결측은_가격_조건만_제외한다() {
		MatchCard noArea = card("A", "seoul", "2.0", 2020, 1000, 100, null);
		MatchCard valid = card("B", "seoul", "2.0", 2010, 1000, 120, "50");
		MatchCard noPrice = card("C", "seoul", "2.0", 2020, 1000, 0, "50");
		List<WorldcupResultInputRound> rounds = skippedRounds();
		rounds.set(0, round(1, MatchType.WITHIN_ZONE, noArea, valid, "A"));
		rounds.set(1, round(2, MatchType.WITHIN_ZONE, noPrice, valid, "C"));

		WorldcupSixtyRoundResult result = calculator.calculate(rounds);

		assertThat(type(result, PersonalityType.NEW_BUILD).eligibleRounds()).isEqualTo(2);
		assertThat(type(result, PersonalityType.NEW_BUILD).supportingRounds()).isEqualTo(2);
		assertThat(type(result, PersonalityType.HIDDEN_VALUE).eligibleRounds()).isZero();
		assertThat(metric(result, MetricType.VALUE).eligibleRounds()).isZero();
	}

	@Test
	void 승인연도와_세대수_0_및_동률은_해당_판별에서만_제외한다() {
		MatchCard unknown = card("A", "seoul", "2.0", 0, 0, 100, "50");
		MatchCard known = card("B", "seoul", "2.0", 2020, 1000, 240, "100");
		WorldcupSixtyRoundResult result = calculator.calculate(
			withFirst(round(1, MatchType.WITHIN_ZONE, unknown, known, "A")));

		assertThat(type(result, PersonalityType.NEW_BUILD).eligibleRounds()).isZero();
		assertThat(type(result, PersonalityType.LARGE_COMPLEX).eligibleRounds()).isZero();
		assertThat(type(result, PersonalityType.HIDDEN_VALUE).eligibleRounds()).isEqualTo(1);
	}

	@Test
	void 근거가_모두_0이면_실제_선택이_있어도_유형과_이미지를_제공하지_않는다() {
		MatchCard high = card("A", "seoul", "1.0", 2000, 500, 120, "50");
		MatchCard low = card("B", "seoul", "3.0", 2010, 1000, 100, "50");
		List<WorldcupResultInputRound> rounds = skippedRounds();
		rounds.set(0, round(1, MatchType.CROSS_ZONE, high, low, "B"));
		WorldcupSixtyRoundResult result = calculator.calculate(rounds);

		assertThat(result.selectedRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LOCATION).eligibleRounds()).isEqualTo(1);
		assertThat(type(result, PersonalityType.LOCATION).supportingRounds()).isZero();
		assertThat(result.types()).allSatisfy(score ->
			assertThat(score.supportingRounds()).isZero());
		assertThat(result.representativeType()).isNull();
		assertThat(result.strength()).isNull();
		assertThat(result.headline()).isEqualTo("오늘은 유형을 계산할 만한 선택이 없어요");
		assertThat(result.shareImageAvailable()).isFalse();
	}

	@Test
	void 점수_동률이면_지지율_다음_판수_다음_정의_순서로_선정한다() {
		MatchCard newer = card("N", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard older = card("O", "seoul", "2.0", 2010, 1000, 100, "50");
		MatchCard larger = card("L", "seoul", "2.0", 2020, 1500, 100, "50");
		MatchCard smaller = card("S", "seoul", "2.0", 2020, 500, 100, "50");
		List<WorldcupResultInputRound> countTie = skippedRounds();
		countTie.set(0, round(1, MatchType.WITHIN_ZONE, newer, older, "N"));
		countTie.set(1, round(2, MatchType.WITHIN_ZONE, newer, older, "O"));
		for (int i = 2; i < 6; i++) {
			countTie.set(i, round(i + 1, MatchType.WITHIN_ZONE, larger, smaller,
				i < 4 ? "L" : "S"));
		}
		assertThat(calculator.calculate(countTie).representativeType())
			.isEqualTo(PersonalityType.LARGE_COMPLEX);

		List<WorldcupResultInputRound> orderTie = skippedRounds();
		orderTie.set(0, round(1, MatchType.WITHIN_ZONE, newer, older, "N"));
		orderTie.set(1, round(2, MatchType.WITHIN_ZONE, larger, smaller, "L"));
		assertThat(calculator.calculate(orderTie).representativeType())
			.isEqualTo(PersonalityType.NEW_BUILD);

		List<WorldcupResultInputRound> rateTie = skippedRounds();
		for (int i = 0; i < 5; i++) {
			rateTie.set(i, round(i + 1, MatchType.WITHIN_ZONE, newer, older, "N"));
		}
		for (int i = 5; i < 14; i++) {
			rateTie.set(i, round(i + 1, MatchType.WITHIN_ZONE, larger, smaller,
				i == 13 ? "S" : "L"));
		}
		assertThat(type(calculator.calculate(rateTie), PersonalityType.NEW_BUILD).score())
			.isEqualByComparingTo(type(calculator.calculate(rateTie), PersonalityType.LARGE_COMPLEX).score());
		assertThat(calculator.calculate(rateTie).representativeType())
			.isEqualTo(PersonalityType.NEW_BUILD);
	}

	@Test
	void 네_지표는_각자_최소_판수를_채워야_비율이_나온다() {
		MatchCard newer = card("N", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard older = card("O", "seoul", "2.0", 2010, 1000, 100, "50");
		MatchCard higher = card("H", "seoul", "1.0", 2020, 1000, 100, "50");
		MatchCard lower = card("D", "seoul", "3.0", 2020, 1000, 100, "50");
		List<WorldcupResultInputRound> rounds = skippedRounds();
		for (int i = 0; i < 5; i++) {
			rounds.set(i, round(i + 1, MatchType.WITHIN_ZONE, newer, older,
				i < 4 ? "N" : "O"));
		}
		for (int i = 5; i < 14; i++) {
			rounds.set(i, round(i + 1, MatchType.CROSS_ZONE, higher, lower, "H"));
		}
		WorldcupSixtyRoundResult insufficient = calculator.calculate(rounds);
		assertThat(metric(insufficient, MetricType.NEW_BUILD).percent())
			.isEqualByComparingTo("80.0");
		assertThat(metric(insufficient, MetricType.LOCATION).state())
			.isEqualTo(MetricState.INSUFFICIENT);
		assertThat(metric(insufficient, MetricType.LOCATION).percent()).isNull();
		assertThat(metric(insufficient, MetricType.VALUE).percent()).isNull();

		rounds.set(14, round(15, MatchType.CROSS_ZONE, higher, lower, "D"));
		WorldcupSixtyRoundResult ready = calculator.calculate(rounds);
		assertThat(metric(ready, MetricType.LOCATION).state()).isEqualTo(MetricState.READY);
		assertThat(metric(ready, MetricType.LOCATION).eligibleRounds()).isEqualTo(10);
		assertThat(metric(ready, MetricType.LOCATION).percent()).isEqualByComparingTo("90.0");
		assertThat(ready.strength()).isEqualTo(Strength.CLEAR);
	}

	@Test
	void 대표_유형의_지지율이_정확히_70퍼센트면_뚜렷한_경향이다() {
		MatchCard newer = card("N", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard older = card("O", "seoul", "2.0", 2010, 1000, 100, "50");
		List<WorldcupResultInputRound> rounds = skippedRounds();
		for (int i = 0; i < 10; i++) {
			rounds.set(i, round(i + 1, MatchType.WITHIN_ZONE, newer, older,
				i < 7 ? "N" : "O"));
		}
		WorldcupSixtyRoundResult result = calculator.calculate(rounds);
		assertThat(result.representativeType()).isEqualTo(PersonalityType.NEW_BUILD);
		assertThat(result.strength()).isEqualTo(Strength.CLEAR);
		assertThat(type(result, PersonalityType.NEW_BUILD).supportPercent())
			.isEqualByComparingTo("70.0");
	}

	@Test
	void 예순_판_입력과_연속된_판_번호를_검증한다() {
		assertThatThrownBy(() -> calculator.calculate(skippedRounds().subList(0, 59)))
			.isInstanceOf(IllegalArgumentException.class);
		List<WorldcupResultInputRound> rounds = skippedRounds();
		WorldcupResultInputRound first = rounds.get(0);
		rounds.set(0, new WorldcupResultInputRound(2, first.gameId(),
			first.gameRoundNumber(), first.matchup(), first.decision(),
			first.selectedComplexId(), first.decidedAt()));
		assertThatThrownBy(() -> calculator.calculate(rounds))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private static WorldcupSixtyRoundResult.TypeScore type(
		WorldcupSixtyRoundResult result, PersonalityType type) {
		return result.types().stream().filter(score -> score.type() == type)
			.findFirst().orElseThrow();
	}

	private static WorldcupSixtyRoundResult.Metric metric(
		WorldcupSixtyRoundResult result, MetricType metric) {
		return result.metrics().stream().filter(value -> value.metric() == metric)
			.findFirst().orElseThrow();
	}

	private static List<WorldcupResultInputRound> withFirst(WorldcupResultInputRound first) {
		List<WorldcupResultInputRound> rounds = skippedRounds();
		rounds.set(0, first);
		return rounds;
	}

	private static List<WorldcupResultInputRound> skippedRounds() {
		MatchCard left = card("A", "seoul", "2.0", 2020, 1000, 100, "50");
		MatchCard right = card("B", "seoul", "2.0", 2020, 1000, 100, "50");
		List<WorldcupResultInputRound> rounds = new ArrayList<>();
		for (int number = 1; number <= 60; number++) {
			rounds.add(round(number, MatchType.WITHIN_ZONE, left, right, null));
		}
		return rounds;
	}

	private static WorldcupResultInputRound round(int number, MatchType type,
		MatchCard left, MatchCard right, String selectedId) {
		return new WorldcupResultInputRound(number, (number - 1) / 10 + 1,
			(number - 1) % 10 + 1, new Matchup(type, left, right),
			selectedId == null ? WorldcupResultInputRound.Decision.SKIPPED
				: WorldcupResultInputRound.Decision.SELECTED,
			selectedId, Instant.parse("2026-12-12T00:00:00Z"));
	}

	private static MatchCard card(String id, String region, String tier,
		int approvalYear, int households, int price, String area) {
		return new MatchCard(id, id, region, "권역", new BigDecimal("4.0"),
			households, approvalYear,
			new MatchCard.RepresentativeSale(area == null ? null : new BigDecimal(area),
				price, LocalDate.of(2026, 12, 1)), id + "-zone", region,
			new BigDecimal(tier));
	}
}
