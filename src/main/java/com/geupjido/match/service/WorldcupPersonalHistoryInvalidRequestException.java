package com.geupjido.match.service;

public class WorldcupPersonalHistoryInvalidRequestException extends RuntimeException {

	public WorldcupPersonalHistoryInvalidRequestException() {
		super("page는 1 이상이고 zoneId는 비어 있지 않아야 합니다.");
	}
}
