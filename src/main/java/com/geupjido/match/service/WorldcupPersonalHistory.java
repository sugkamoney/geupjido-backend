package com.geupjido.match.service;

import java.time.Instant;
import java.util.List;

import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupPersonalChoice.Candidate;

/** 최근 실제 선택과 조회 시점의 단지 쌍 유효표를 결합한 개인 기록. */
public record WorldcupPersonalHistory(
	int page,
	int pageSize,
	int totalCount,
	int totalPages,
	List<Entry> items
) {
	public enum RatioState {
		VISIBLE, COLLECTING
	}

	public record Consensus(
		RatioState state,
		Integer selectedPercent,
		Long validVoteCount
	) {
	}

	public record Entry(
		Instant selectedAt,
		MatchType matchType,
		Candidate left,
		Candidate right,
		String selectedComplexId,
		Consensus consensus
	) {
	}
}
