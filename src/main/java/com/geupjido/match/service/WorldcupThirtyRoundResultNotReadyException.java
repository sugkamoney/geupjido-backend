package com.geupjido.match.service;

public class WorldcupThirtyRoundResultNotReadyException extends RuntimeException {

	public WorldcupThirtyRoundResultNotReadyException() {
		super("오늘 일반 월드컵 30판을 마친 뒤 결과를 볼 수 있습니다.");
	}
}
