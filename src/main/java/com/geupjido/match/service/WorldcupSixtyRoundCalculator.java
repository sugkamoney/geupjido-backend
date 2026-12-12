package com.geupjido.match.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupResultInputRound;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Metric;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricState;
import com.geupjido.match.service.WorldcupSixtyRoundResult.MetricType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.PersonalityType;
import com.geupjido.match.service.WorldcupSixtyRoundResult.Strength;
import com.geupjido.match.service.WorldcupSixtyRoundResult.TypeScore;

/** 저장된 대진 카드와 선택으로만 60판 성향·지표를 계산한다. */
@Component
public class WorldcupSixtyRoundCalculator {

	private static final int RESULT_ROUNDS = 60;
	private static final BigDecimal FIVE = BigDecimal.valueOf(5);
	private static final BigDecimal SIX = BigDecimal.valueOf(6);
	private static final String NO_TYPE_HEADLINE = "오늘은 유형을 계산할 만한 선택이 없어요";

	public WorldcupSixtyRoundResult calculate(List<WorldcupResultInputRound> rounds) {
		Objects.requireNonNull(rounds);
		if (rounds.size() != RESULT_ROUNDS) {
			throw new IllegalArgumentException("60판 결과 입력은 확정된 첫 60판이어야 합니다.");
		}

		Map<PersonalityType, Counter> types = counters(PersonalityType.class);
		Map<MetricType, Counter> metrics = counters(MetricType.class);
		int selected = 0;
		for (int index = 0; index < rounds.size(); index++) {
			WorldcupResultInputRound round = Objects.requireNonNull(rounds.get(index));
			if (round.dailyRoundNumber() != index + 1) {
				throw new IllegalArgumentException("60판 결과 입력의 하루 판 번호가 연속되어야 합니다.");
			}
			if (round.decision() == WorldcupResultInputRound.Decision.SKIPPED) {
				continue;
			}
			selected++;
			MatchCard left = round.matchup().left();
			MatchCard right = round.matchup().right();
			boolean selectedLeft = left.complexId().equals(round.selectedComplexId());
			PriceComparison price = comparePrice(left, right);
			if (round.matchup().type() == MatchType.CROSS_ZONE) {
				countCrossZone(types, metrics, left, right, selectedLeft, price);
			} else if (round.matchup().type() == MatchType.WITHIN_ZONE) {
				countWithinZone(types, metrics, left, right, selectedLeft, price);
			} else {
				throw new IllegalStateException("저장된 월드컵 대진 종류를 확인할 수 없습니다.");
			}
		}

		List<TypeScore> typeScores = new ArrayList<>();
		TypeScore representative = null;
		for (PersonalityType type : PersonalityType.values()) {
			TypeScore score = typeScore(type, types.get(type));
			typeScores.add(score);
			if (score.supportingRounds() > 0
				&& (representative == null || compare(score, representative) > 0)) {
				representative = score;
			}
		}

		List<Metric> axisMetrics = new ArrayList<>();
		for (MetricType metric : MetricType.values()) {
			Counter count = metrics.get(metric);
			int minimum = metric == MetricType.LOCATION ? 10 : 5;
			boolean ready = count.eligible >= minimum;
			axisMetrics.add(new Metric(metric, count.eligible, count.supporting, minimum,
				ready ? MetricState.READY : MetricState.INSUFFICIENT,
				ready ? percent(count.supporting, count.eligible) : null));
		}

		PersonalityType type = representative == null ? null : representative.type();
		Strength strength = representative == null ? null
			: representative.eligibleRounds() >= 5
				&& representative.supportingRounds() * 10 >= representative.eligibleRounds() * 7
				? Strength.CLEAR : Strength.EARLY;
		String headline = type == null ? NO_TYPE_HEADLINE
			: "오늘의 선택은 " + type.label() + "에 가까워요";
		return new WorldcupSixtyRoundResult(selected, RESULT_ROUNDS - selected,
			type, strength, headline, type != null,
			List.copyOf(typeScores), List.copyOf(axisMetrics));
	}

	private void countCrossZone(Map<PersonalityType, Counter> types,
		Map<MetricType, Counter> metrics, MatchCard left, MatchCard right,
		boolean selectedLeft, PriceComparison price) {
		if (left.initialTier() != null && right.initialTier() != null) {
			int order = left.initialTier().compareTo(right.initialTier());
			if (order != 0) {
				boolean higherTierIsLeft = order < 0;
				boolean choseHigherTier = selectedLeft == higherTierIsLeft;
				metrics.get(MetricType.LOCATION).add(choseHigherTier);
				MatchCard higher = higherTierIsLeft ? left : right;
				MatchCard lower = higherTierIsLeft ? right : left;
				boolean older = validYear(higher) && validYear(lower)
					&& lower.approvalYear() - higher.approvalYear() >= 5;
				boolean smaller = validHouseholds(higher) && validHouseholds(lower)
					&& lower.households() - higher.households() >= 500;
				boolean moreExpensive = price != null && price.gapAtLeastTwentyPercent()
					&& price.moreExpensiveIsLeft() == higherTierIsLeft;
				if (older || smaller || moreExpensive) {
					types.get(PersonalityType.LOCATION).add(choseHigherTier);
				}
			}
		}

		boolean leftSeoul = "seoul".equals(left.regionCode());
		boolean rightSeoul = "seoul".equals(right.regionCode());
		boolean leftMetro = isGyeonggiOrIncheon(left.regionCode());
		boolean rightMetro = isGyeonggiOrIncheon(right.regionCode());
		if ((leftSeoul && rightMetro) || (rightSeoul && leftMetro)) {
			boolean choseSeoul = selectedLeft == leftSeoul;
			types.get(PersonalityType.SEOUL).add(choseSeoul);
			types.get(PersonalityType.METRO_AREA).add(!choseSeoul);
		}
	}

	private void countWithinZone(Map<PersonalityType, Counter> types,
		Map<MetricType, Counter> metrics, MatchCard left, MatchCard right,
		boolean selectedLeft, PriceComparison price) {
		if (validYear(left) && validYear(right)
			&& Math.abs(left.approvalYear() - right.approvalYear()) >= 5) {
			boolean choseNewer = selectedLeft == (left.approvalYear() > right.approvalYear());
			types.get(PersonalityType.NEW_BUILD).add(choseNewer);
			metrics.get(MetricType.NEW_BUILD).add(choseNewer);
		}
		if (validHouseholds(left) && validHouseholds(right)
			&& Math.abs(left.households() - right.households()) >= 500) {
			boolean choseLarger = selectedLeft == (left.households() > right.households());
			types.get(PersonalityType.LARGE_COMPLEX).add(choseLarger);
			metrics.get(MetricType.LARGE_COMPLEX).add(choseLarger);
		}
		if (price != null && price.gapAtLeastTwentyPercent()) {
			boolean choseCheaper = selectedLeft != price.moreExpensiveIsLeft();
			types.get(PersonalityType.HIDDEN_VALUE).add(choseCheaper);
			metrics.get(MetricType.VALUE).add(choseCheaper);
		}
	}

	private static PriceComparison comparePrice(MatchCard left, MatchCard right) {
		if (!validPrice(left) || !validPrice(right)) {
			return null;
		}
		// 가격/면적의 순서와 20% 경계를 나눗셈 반올림 없이 비교한다.
		BigDecimal leftScaled = BigDecimal.valueOf(left.representativeSale().priceTenThousandWon())
			.multiply(right.representativeSale().exclusiveAreaSquareMeters());
		BigDecimal rightScaled = BigDecimal.valueOf(right.representativeSale().priceTenThousandWon())
			.multiply(left.representativeSale().exclusiveAreaSquareMeters());
		int order = leftScaled.compareTo(rightScaled);
		if (order == 0) {
			return new PriceComparison(false, false);
		}
		BigDecimal expensive = order > 0 ? leftScaled : rightScaled;
		BigDecimal cheap = order > 0 ? rightScaled : leftScaled;
		return new PriceComparison(order > 0,
			expensive.multiply(FIVE).compareTo(cheap.multiply(SIX)) >= 0);
	}

	private static boolean validPrice(MatchCard card) {
		return card.representativeSale() != null
			&& card.representativeSale().priceTenThousandWon() > 0
			&& card.representativeSale().exclusiveAreaSquareMeters() != null
			&& card.representativeSale().exclusiveAreaSquareMeters().signum() > 0;
	}

	private static boolean validYear(MatchCard card) {
		return card.approvalYear() > 0;
	}

	private static boolean validHouseholds(MatchCard card) {
		return card.households() > 0;
	}

	private static boolean isGyeonggiOrIncheon(String code) {
		return "gyeonggi".equals(code) || "incheon".equals(code);
	}

	private static <E extends Enum<E>> Map<E, Counter> counters(Class<E> type) {
		Map<E, Counter> counters = new EnumMap<>(type);
		for (E value : type.getEnumConstants()) {
			counters.put(value, new Counter());
		}
		return counters;
	}

	private static TypeScore typeScore(PersonalityType type, Counter count) {
		BigDecimal score = BigDecimal.valueOf(2L * count.supporting - count.eligible)
			.divide(BigDecimal.valueOf(count.eligible + 5L), 4, RoundingMode.HALF_UP);
		return new TypeScore(type, count.eligible, count.supporting, score,
			count.eligible == 0 ? null : percent(count.supporting, count.eligible));
	}

	/** 점수와 동점은 반올림 전 정수 비율로 비교한다. */
	private static int compare(TypeScore left, TypeScore right) {
		long leftScore = (2L * left.supportingRounds() - left.eligibleRounds())
			* (right.eligibleRounds() + 5L);
		long rightScore = (2L * right.supportingRounds() - right.eligibleRounds())
			* (left.eligibleRounds() + 5L);
		int scoreOrder = Long.compare(leftScore, rightScore);
		if (scoreOrder != 0) {
			return scoreOrder;
		}
		int rateOrder = Long.compare((long) left.supportingRounds() * right.eligibleRounds(),
			(long) right.supportingRounds() * left.eligibleRounds());
		if (rateOrder != 0) {
			return rateOrder;
		}
		int countOrder = Integer.compare(left.eligibleRounds(), right.eligibleRounds());
		return countOrder != 0 ? countOrder
			: Integer.compare(right.type().ordinal(), left.type().ordinal());
	}

	private static BigDecimal percent(int numerator, int denominator) {
		return BigDecimal.valueOf(numerator * 100L)
			.divide(BigDecimal.valueOf(denominator), 1, RoundingMode.HALF_UP);
	}

	private static final class Counter {
		private int eligible;
		private int supporting;

		private void add(boolean supported) {
			eligible++;
			if (supported) {
				supporting++;
			}
		}
	}

	private record PriceComparison(boolean moreExpensiveIsLeft,
		boolean gapAtLeastTwentyPercent) {
	}
}
