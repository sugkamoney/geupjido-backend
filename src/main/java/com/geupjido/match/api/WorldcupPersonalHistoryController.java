package com.geupjido.match.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.geupjido.match.service.WorldcupPersonalHistoryService;
import com.geupjido.user.api.AnonymousVisitorCookie;

@RestController
@RequestMapping(path = "/api/v1/worldcup/selections/history",
	produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "월드컵")
public class WorldcupPersonalHistoryController {

	private final WorldcupPersonalHistoryService service;
	private final AnonymousVisitorCookie visitorCookie;

	public WorldcupPersonalHistoryController(WorldcupPersonalHistoryService service,
		AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@GetMapping
	@Operation(summary = "내 월드컵 선택 기록과 대진별 조회 시점 같은 선택 비율 조회")
	@ApiResponse(responseCode = "200", description = "개인 기록 페이지 또는 무쿠키 빈 목록")
	@ApiResponse(responseCode = "400", description = "잘못된 페이지 또는 빈 권역 ID",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<WorldcupPersonalHistoryResponse> get(
		@RequestParam(defaultValue = "1") int page,
		@RequestParam(required = false) String zoneId,
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		var anonymousId = visitorCookie.identify(cookieValue).orElse(null);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupPersonalHistoryResponse.from(service.get(anonymousId, zoneId, page)));
	}
}
