package com.geupjido.match.model;

/** 조회 시점의 순서 무관 단지 쌍 유효표와 서로 다른 방문자 수. */
public record WorldcupPairVoteTally(
	WorldcupPairKey pair,
	long firstVotes,
	long totalVotes,
	long distinctVisitors
) {
}
