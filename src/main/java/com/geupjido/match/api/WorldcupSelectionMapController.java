package com.geupjido.match.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.geupjido.match.service.WorldcupSelectionMapService;
import com.geupjido.user.api.AnonymousVisitorCookie;

@RestController
@RequestMapping(path = "/api/v1/worldcup/selections/map",
	produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "월드컵")
public class WorldcupSelectionMapController {

	private final WorldcupSelectionMapService service;
	private final AnonymousVisitorCookie visitorCookie;

	public WorldcupSelectionMapController(WorldcupSelectionMapService service,
		AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@GetMapping
	@Operation(summary = "내 선택 지도 권역별 누적 비교·선택·표시 단계 조회")
	public ResponseEntity<WorldcupSelectionMapResponse> get(
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		var anonymousId = visitorCookie.identify(cookieValue).orElse(null);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(WorldcupSelectionMapResponse.from(service.get(anonymousId)));
	}
}
