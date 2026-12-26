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

import com.geupjido.match.service.WorldcupSixtyRoundResultNotFoundException;
import com.geupjido.match.service.WorldcupSixtyRoundResultService;
import com.geupjido.user.api.AnonymousVisitorCookie;

@RestController
@RequestMapping(path = "/api/v1/worldcup/results/60", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "월드컵")
public class WorldcupSixtyRoundResultController {

	private final WorldcupSixtyRoundResultService service;
	private final AnonymousVisitorCookie visitorCookie;

	public WorldcupSixtyRoundResultController(WorldcupSixtyRoundResultService service,
		AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@GetMapping
	@Operation(summary = "오늘 월드컵 60판의 개인 성향과 네 지표 조회")
	@ApiResponse(responseCode = "200", description = "60판 결과 또는 같은 날 결과 재조회")
	@ApiResponse(responseCode = "404", description = "익명 방문 기록 없음",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	@ApiResponse(responseCode = "409", description = "오늘 일반 월드컵 60판 미완료",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<WorldcupSixtyRoundResultResponse> getToday(
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		UUID anonymousId = visitorCookie.identify(cookieValue)
			.orElseThrow(WorldcupSixtyRoundResultNotFoundException::new);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupSixtyRoundResultResponse.from(service.getToday(anonymousId)));
	}

	@GetMapping("/latest")
	@Operation(summary = "마지막으로 완료한 월드컵 60판 결과 조회",
		description = "다음 60판을 완료할 때까지 직전 완료 결과를 반환합니다. date는 그 결과의 한국 날짜입니다.")
	@ApiResponse(responseCode = "200", description = "마지막 완료 결과. 대표 유형이 없으면 representativeType은 null")
	@ApiResponse(responseCode = "404", description = "익명 방문 기록 또는 완료한 60판 결과 없음",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<WorldcupSixtyRoundResultResponse> getLatest(
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		UUID anonymousId = visitorCookie.identify(cookieValue)
			.orElseThrow(WorldcupSixtyRoundResultNotFoundException::new);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupSixtyRoundResultResponse.from(service.getLatest(anonymousId)));
	}
}
