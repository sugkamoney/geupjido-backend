package com.geupjido.match.repository;

import java.util.List;
import java.util.UUID;

import com.geupjido.match.model.WorldcupSelectionMapZoneCounts;

public interface WorldcupSelectionMapRepository {

	/** 쿠키가 없으면 anonymousId가 null이며 모든 권역의 0회 상태를 반환한다. */
	List<WorldcupSelectionMapZoneCounts> findAllZoneCounts(UUID anonymousId);
}
