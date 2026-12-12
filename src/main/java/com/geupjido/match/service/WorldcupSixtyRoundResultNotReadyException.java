package com.geupjido.match.service;

public class WorldcupSixtyRoundResultNotReadyException extends RuntimeException {

	public WorldcupSixtyRoundResultNotReadyException() {
		super("오늘 일반 월드컵 60판을 마친 뒤 결과를 볼 수 있습니다.");
	}
}
