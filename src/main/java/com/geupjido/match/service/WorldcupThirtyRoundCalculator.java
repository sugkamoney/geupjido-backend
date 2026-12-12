package com.geupjido.match.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.geupjido.match.model.MatchCard;
import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupResultInputRound;

/** 저장된 30판 입력을 초기 급지 순서 결과로 계산한다. */
@Component
public class WorldcupThirtyRoundCalculator {

	private static final int RESULT_ROUNDS = 30;
	private static final int MIN_COMPARABLE_ROUNDS = 10;
	private static final String INSUFFICIENT_HEADLINE =
		"아직 선택 성향을 말하기에는 비교한 판이 적어요";

	/**
	 * 첫 30판의 선택·넘김을 각 한 번씩 센다. 선택한 판은 대진 종류, 양쪽 초기 급지의
	 * 존재·동률 여부를 확인한 뒤 비교 가능한 판에서만 같게/다르게를 판정한다.
	 * 0판, 1~9판, 10판 이상의 표시 상태와 30%·70% 경계는 이슈 #227의 계약을 따른다.
	 */
	public WorldcupThirtyRoundResult calculate(List<WorldcupResultInputRound> rounds) {
		Objects.requireNonNull(rounds);
		if (rounds.size() != RESULT_ROUNDS) {
			throw new IllegalArgumentException("30판 결과 입력은 확정된 첫 30판이어야 합니다.");
		}

		int selected = 0;
		int skipped = 0;
		int aligned = 0;
		int different = 0;
		int sameZone = 0;
		int sameTier = 0;
		int missingInitialTier = 0;
		for (int index = 0; index < rounds.size(); index++) {
			WorldcupResultInputRound round = Objects.requireNonNull(rounds.get(index));
			if (round.dailyRoundNumber() != index + 1) {
				throw new IllegalArgumentException("30판 결과 입력의 하루 판 번호가 연속되어야 합니다.");
			}
			if (round.decision() == WorldcupResultInputRound.Decision.SKIPPED) {
				skipped++;
				continue;
			}
			selected++;
			if (round.matchup().type() == MatchType.WITHIN_ZONE) {
				sameZone++;
				continue;
			}
			if (round.matchup().type() != MatchType.CROSS_ZONE) {
				throw new IllegalStateException("저장된 월드컵 대진 종류를 확인할 수 없습니다.");
			}
			MatchCard left = round.matchup().left();
			MatchCard right = round.matchup().right();
			if (left.initialTier() == null || right.initialTier() == null) {
				missingInitialTier++;
				continue;
			}
			int tierOrder = left.initialTier().compareTo(right.initialTier());
			if (tierOrder == 0) {
				sameTier++;
				continue;
			}
			boolean selectedLeft = left.complexId().equals(round.selectedComplexId());
			boolean selectedHigherTier = tierOrder < 0 ? selectedLeft : !selectedLeft;
			if (selectedHigherTier) {
				aligned++;
			} else {
				different++;
			}
		}

		int comparable = aligned + different;
		if (comparable == 0) {
			WorldcupThirtyRoundResult.State state = selected == 0
				? WorldcupThirtyRoundResult.State.ALL_SKIPPED
				: WorldcupThirtyRoundResult.State.NO_COMPARABLE;
			String headline = selected == 0
				? "30판을 모두 넘겼어요" : "비교할 수 있는 판이 없어요";
			return new WorldcupThirtyRoundResult(selected, skipped, 0, 0, 0,
				sameZone, sameTier, missingInitialTier, state, null, null, headline);
		}
		if (comparable < MIN_COMPARABLE_ROUNDS) {
			return new WorldcupThirtyRoundResult(selected, skipped, comparable,
				aligned, different, sameZone, sameTier, missingInitialTier,
				WorldcupThirtyRoundResult.State.INSUFFICIENT,
				null, null, INSUFFICIENT_HEADLINE);
		}

		WorldcupThirtyRoundResult.Tendency tendency;
		String headline;
		// 화면 비율을 반올림하기 전에 실제 분자·분모로 경계를 판단한다.
		if (aligned * 10 >= comparable * 7) {
			tendency = WorldcupThirtyRoundResult.Tendency.ALIGNED;
			headline = "이번에는 급지 순서와 같은 쪽을 주로 골랐어요";
		} else if (aligned * 10 <= comparable * 3) {
			tendency = WorldcupThirtyRoundResult.Tendency.DIFFERENT;
			headline = "이번에는 다른 쪽을 주로 골랐어요";
		} else {
			tendency = WorldcupThirtyRoundResult.Tendency.MIXED;
			headline = "이번에는 같은 쪽도, 다른 쪽도 골랐어요";
		}
		BigDecimal alignedPercent = BigDecimal.valueOf(aligned * 100L)
			.divide(BigDecimal.valueOf(comparable), 1, RoundingMode.HALF_UP);
		return new WorldcupThirtyRoundResult(selected, skipped, comparable,
			aligned, different, sameZone, sameTier, missingInitialTier,
			WorldcupThirtyRoundResult.State.READY, tendency, alignedPercent, headline);
	}
}
