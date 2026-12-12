package com.geupjido.match.repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.geupjido.match.model.WorldcupPairKey;
import com.geupjido.match.model.WorldcupPairVoteTally;
import com.geupjido.match.model.WorldcupPersonalChoice;

public interface WorldcupPersonalHistoryRepository {

	/** 필터에 해당하는 실제 선택의 최신 100건. */
	List<WorldcupPersonalChoice> findRecentChoices(UUID anonymousId, String zoneId);

	/** 현재 페이지의 순서 무관 단지 쌍을 한 DB 요청에서 조회한다. */
	Map<WorldcupPairKey, WorldcupPairVoteTally> findPairTallies(List<WorldcupPairKey> pairs);
}
