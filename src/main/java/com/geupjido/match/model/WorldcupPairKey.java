package com.geupjido.match.model;

/** 좌우 표시 순서와 관계없이 같은 두 단지를 가리키는 키. */
public record WorldcupPairKey(String firstComplexId, String secondComplexId) {

	public static WorldcupPairKey of(String leftComplexId, String rightComplexId) {
		return leftComplexId.compareTo(rightComplexId) < 0
			? new WorldcupPairKey(leftComplexId, rightComplexId)
			: new WorldcupPairKey(rightComplexId, leftComplexId);
	}
}
