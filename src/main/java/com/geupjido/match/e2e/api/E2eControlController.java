package com.geupjido.match.e2e.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.geupjido.match.api.ApiErrorResponse;
import com.geupjido.match.e2e.service.E2eControlException;
import com.geupjido.match.e2e.service.E2eControlService;
import com.geupjido.match.e2e.service.E2eControlService.PublicationState;
import com.geupjido.user.api.AnonymousVisitorCookie;

/** 격리 E2E 인스턴스의 상태만 설정한다. 일반 API에는 등록하지 않는다. */
@RestController
@Profile("e2e")
@RequestMapping(path = "/__e2e", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "E2E 제어", description = "격리 테스트 인스턴스 전용. 공유 개발·운영에서는 제공하지 않음")
public class E2eControlController {

	private final E2eControlService service;
	private final AnonymousVisitorCookie visitorCookie;

	public E2eControlController(E2eControlService service,
		AnonymousVisitorCookie visitorCookie) {
		this.service = service;
		this.visitorCookie = visitorCookie;
	}

	@PostMapping("/reset")
	@Operation(summary = "게임·투표·발행 상태를 비우고 #246 시드와 고정 시각으로 복원")
	@ApiResponse(responseCode = "200", description = "E2E 상태 초기화")
	public ResponseEntity<E2eControlService.ResetResult> reset() {
		return noStore(service.reset());
	}

	@PutMapping(path = "/clock", consumes = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "E2E 서버 시각 설정")
	@ApiResponse(responseCode = "200", description = "설정된 UTC 시각과 한국 날짜")
	@ApiResponse(responseCode = "400", description = "시각 형식 오류",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<E2eControlService.ClockResult> setClock(
		@RequestBody(required = false) ClockRequest request) {
		return noStore(service.setClock(request == null ? null : request.now()));
	}

	@PutMapping(path = "/visitors/current/progress", consumes = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "현재 방문자의 오늘 일반 월드컵 완료 판 수 설정")
	@ApiResponse(responseCode = "200", description = "재현된 진행 상태")
	@ApiResponse(responseCode = "400", description = "판 수 오류",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<E2eControlService.ProgressResult> setProgress(
		@RequestBody(required = false) ProgressRequest request,
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		AnonymousVisitorCookie.Visitor visitor = visitorCookie.identifyForStart(cookieValue);
		var result = service.setProgress(visitor.anonymousId(),
			request == null ? null : request.completedRounds());
		return noStoreWithCookie(result, visitor);
	}

	@PutMapping(path = "/pairs/current/visitors", consumes = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "현재 게임의 다음 단지 쌍에 다른 방문자의 선택 수 설정")
	@ApiResponse(responseCode = "200", description = "다른 방문자의 선택 수 설정")
	@ApiResponse(responseCode = "400", description = "방문자 수 오류",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	@ApiResponse(responseCode = "404", description = "진행 중인 게임 없음",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	@ApiResponse(responseCode = "409", description = "완료한 게임 또는 이미 투표한 단지 쌍",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<E2eControlService.PairVisitorsResult> setPairVisitors(
		@RequestBody(required = false) PairVisitorsRequest request,
		@CookieValue(name = AnonymousVisitorCookie.NAME, required = false) String cookieValue) {
		UUID visitorId = visitorCookie.identify(cookieValue).orElseThrow(() ->
			new E2eControlException("E2E_GAME_NOT_FOUND", "브라우저 방문자 쿠키가 없습니다."));
		return noStore(service.setPairVisitors(visitorId,
			request == null ? null : request.otherVisitorCount(),
			request == null ? null : request.leftChoiceCount()));
	}

	@PutMapping(path = "/publication", consumes = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "권역의 모으는 중·발행됨 상태와 다음 반영 시각 설정")
	@ApiResponse(responseCode = "200", description = "설정된 권역 급지와 집계 상태")
	@ApiResponse(responseCode = "400", description = "권역·급지·집계 수치 오류",
		content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
	public ResponseEntity<E2eControlService.PublicationResult> setPublication(
		@RequestBody(required = false) PublicationRequest request) {
		if (request == null) {
			throw new E2eControlException("E2E_INVALID_REQUEST", "발행 상태 요청 본문이 필요합니다.");
		}
		return noStore(service.setPublication(request.zoneId(), request.state(),
			request.tier(), request.validVotes(), request.participantCount(),
			request.crossZoneVotes(), request.nextScheduledAt()));
	}

	private static <T> ResponseEntity<T> noStore(T body) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}

	private static <T> ResponseEntity<T> noStoreWithCookie(T body,
		AnonymousVisitorCookie.Visitor visitor) {
		ResponseEntity.BodyBuilder response = ResponseEntity.ok()
			.cacheControl(CacheControl.noStore());
		if (visitor.setCookie() != null) {
			response.header(HttpHeaders.SET_COOKIE, visitor.setCookie());
		}
		return response.body(body);
	}

	public record ClockRequest(
		@Schema(description = "UTC 오프셋을 포함한 ISO-8601 시각", example = "2026-12-15T14:59:59+09:00")
		Instant now) {
	}

	public record ProgressRequest(
		@Schema(description = "오늘 완료한 일반 월드컵 판 수", minimum = "0", maximum = "60")
		Integer completedRounds) {
	}

	public record PairVisitorsRequest(
		@Schema(description = "현재 방문자를 제외한, 다음 판의 단지 쌍에 투표한 방문자 수",
			minimum = "0", maximum = "100") Integer otherVisitorCount,
		@Schema(description = "그중 왼쪽 단지를 선택한 방문자 수", minimum = "0")
		Integer leftChoiceCount) {
	}

	public record PublicationRequest(
		@Schema(description = "#246 시드 권역 ID", example = "e2e-seoul-a") String zoneId,
		PublicationState state,
		@Schema(description = "PUBLISHED에서만 입력하는 민심 급지", example = "2.4") BigDecimal tier,
		Integer validVotes,
		Integer participantCount,
		Integer crossZoneVotes,
		@Schema(description = "지도 상태 카드에 표시할 다음 반영 시각. null이면 표시하지 않음")
		Instant nextScheduledAt) {
	}
}
