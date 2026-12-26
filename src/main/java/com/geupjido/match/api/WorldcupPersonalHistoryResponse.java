package com.geupjido.match.api;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.geupjido.match.model.MatchType;
import com.geupjido.match.model.WorldcupPersonalChoice.Candidate;
import com.geupjido.match.service.WorldcupPersonalHistory;
import com.geupjido.match.service.WorldcupPersonalHistory.RatioState;

@Schema(description = "일반 월드컵에서 실제로 고른 개인 대진 최근 100건의 페이지")
public record WorldcupPersonalHistoryResponse(
	@Schema(description = "1부터 시작하는 요청 페이지") int page,
	@Schema(description = "한 페이지 항목 수. 항상 4") int pageSize,
	@Schema(description = "전체 또는 권역 필터에 맞는 최신 최대 100건의 수") int totalCount,
	@Schema(description = "4건씩 나눈 전체 페이지 수. 기록이 없으면 0") int totalPages,
	List<Entry> items
) {
	public static WorldcupPersonalHistoryResponse from(WorldcupPersonalHistory history) {
		return new WorldcupPersonalHistoryResponse(history.page(), history.pageSize(),
			history.totalCount(), history.totalPages(), history.items().stream().map(item ->
				new Entry(item.selectedAt(), item.matchType(), CandidateResponse.from(item.left()),
					CandidateResponse.from(item.right()), item.selectedComplexId(),
					new ConsensusResponse(item.consensus().state(),
						item.consensus().selectedPercent(),
						item.consensus().validVoteCount()))).toList());
	}

	@Schema(name = "WorldcupPersonalHistoryEntry")
	public record Entry(
		@Schema(description = "내가 당시 단지를 고른 시각") Instant selectedAt,
		@Schema(description = "저장된 대진 종류") MatchType matchType,
		CandidateResponse left,
		CandidateResponse right,
		@Schema(description = "내가 고른 단지 ID") String selectedComplexId,
		@Schema(description = "같은 단지 쌍의 조회 시점 누적 유효표")
		ConsensusResponse consensus
	) {
	}

	public record CandidateResponse(
		String complexId, String name, String zoneId, String zoneName,
		@Schema(description = "저장된 단지 카드의 시·구 이름. 없으면 투표 당시 권역의 시·구 이름") String cityName
	) {
		private static CandidateResponse from(Candidate candidate) {
			return new CandidateResponse(candidate.complexId(), candidate.name(),
				candidate.zoneId(), candidate.zoneName(), candidate.cityName());
		}
	}

	public record ConsensusResponse(
		@Schema(description = "10개 이상 서로 다른 방문자면 VISIBLE, 그전에는 COLLECTING")
		RatioState state,
		@Schema(description = "조회 시점에 내가 고른 쪽의 같은 선택 비율. COLLECTING이면 null",
			nullable = true) Integer selectedPercent,
		@Schema(description = "조회 시점 유효 선택 표 수. 방문자 수가 아님. COLLECTING이면 null",
			nullable = true) Long validVoteCount
	) {
	}
}
