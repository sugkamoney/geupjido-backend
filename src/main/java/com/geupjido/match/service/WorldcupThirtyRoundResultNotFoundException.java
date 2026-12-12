package com.geupjido.match.service;

public class WorldcupThirtyRoundResultNotFoundException extends RuntimeException {

	public WorldcupThirtyRoundResultNotFoundException() {
		super("조회할 월드컵 방문 기록이 없습니다.");
	}
}
