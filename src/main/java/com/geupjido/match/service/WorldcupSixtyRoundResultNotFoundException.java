package com.geupjido.match.service;

public class WorldcupSixtyRoundResultNotFoundException extends RuntimeException {

	public WorldcupSixtyRoundResultNotFoundException() {
		this("조회할 월드컵 방문 기록이 없습니다.");
	}

	public WorldcupSixtyRoundResultNotFoundException(String message) {
		super(message);
	}
}
