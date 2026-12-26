package com.geupjido.match.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.geupjido.match.service.WorldcupMyRecordService;
import com.geupjido.user.api.AnonymousVisitorCookie;

@RestController
@RequestMapping(path = "/api/v1/worldcup/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "월드컵")
public class WorldcupMyRecordController {

	private final WorldcupMyRecordService service;
	private final AnonymousVisitorCookie visitorCookie;

	public WorldcupMyRecordController(WorldcupMyRecordService service, AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@GetMapping
	@Operation(summary = "월드컵 내 기록 요약 조회",
		description = "익명 이름·번호, 누적 비교 판 수, 오늘 진행, 다음 반영 시각과 마지막 60판 완료 날짜를 반환합니다.")
	@ApiResponse(responseCode = "200", description = "개인 요약 또는 유효한 쿠키가 없는 방문자의 초기 상태")
	public ResponseEntity<WorldcupMyRecordResponse> get(
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		var summary = service.get(visitorCookie.identify(cookieValue).orElse(null));
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupMyRecordResponse.from(summary));
	}
}
