package com.geupjido.match.model;

import java.time.Instant;
import java.util.Objects;

/** 개인 결과 계산에 사용할, 저장된 대진과 한 판의 확정 기록. */
public record WorldcupResultInputRound(
	int dailyRoundNumber,
	long gameId,
	int gameRoundNumber,
	Matchup matchup,
	Decision decision,
	String selectedComplexId,
	Instant decidedAt
) {
	public enum Decision {
		SELECTED, SKIPPED
	}

	public WorldcupResultInputRound {
		Objects.requireNonNull(matchup);
		Objects.requireNonNull(decision);
		Objects.requireNonNull(decidedAt);
		if (dailyRoundNumber < 1 || gameRoundNumber < 1) {
			throw new IllegalArgumentException("월드컵 판 번호는 1 이상이어야 합니다.");
		}
		if (decision == Decision.SELECTED
			&& !Objects.equals(selectedComplexId, matchup.left().complexId())
			&& !Objects.equals(selectedComplexId, matchup.right().complexId())) {
			throw new IllegalArgumentException("저장된 대진에 없는 단지는 선택 기록이 될 수 없습니다.");
		}
		if (decision == Decision.SKIPPED && selectedComplexId != null) {
			throw new IllegalArgumentException("건너뛴 판에는 선택한 단지가 없어야 합니다.");
		}
	}
}
