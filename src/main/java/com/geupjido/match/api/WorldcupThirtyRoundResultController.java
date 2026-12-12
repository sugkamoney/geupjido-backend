package com.geupjido.match.api;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.geupjido.match.service.WorldcupThirtyRoundResultNotFoundException;
import com.geupjido.match.service.WorldcupThirtyRoundResultService;
import com.geupjido.user.api.AnonymousVisitorCookie;

@RestController
@RequestMapping(path = "/api/v1/worldcup/results/30", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "월드컵")
public class WorldcupThirtyRoundResultController {

	private final WorldcupThirtyRoundResultService service;
	private final AnonymousVisitorCookie visitorCookie;

	public WorldcupThirtyRoundResultController(WorldcupThirtyRoundResultService service,
		AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@GetMapping
	@Operation(summary = "오늘 월드컵 30판의 초기 급지 순서 비교 결과 조회")
	@ApiResponse(responseCode = "200", description = "30판 결과 또는 같은 날 결과 재조회")
	@ApiResponse(responseCode = "404", description = "익명 방문 기록 없음",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	@ApiResponse(responseCode = "409", description = "오늘 일반 월드컵 30판 미완료",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<WorldcupThirtyRoundResultResponse> getToday(
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		UUID anonymousId = visitorCookie.identify(cookieValue)
			.orElseThrow(WorldcupThirtyRoundResultNotFoundException::new);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupThirtyRoundResultResponse.from(service.getToday(anonymousId)));
	}
}
