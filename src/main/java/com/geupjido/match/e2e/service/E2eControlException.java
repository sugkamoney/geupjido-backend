package com.geupjido.match.e2e.service;

/** 테스트 제어 요청의 오류를 공통 API 오류 응답으로 변환한다. */
public class E2eControlException extends RuntimeException {

	private final String code;

	public E2eControlException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String code() {
		return code;
	}
}
