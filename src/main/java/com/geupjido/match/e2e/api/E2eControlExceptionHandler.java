package com.geupjido.match.e2e.api;

import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.geupjido.match.api.ApiErrorResponse;
import com.geupjido.match.e2e.service.E2eControlException;

@RestControllerAdvice(assignableTypes = E2eControlController.class)
@Profile("e2e")
public class E2eControlExceptionHandler {

	@ExceptionHandler(E2eControlException.class)
	public ResponseEntity<ApiErrorResponse> handle(E2eControlException exception) {
		HttpStatus status = switch (exception.code()) {
			case "E2E_GAME_NOT_FOUND" -> HttpStatus.NOT_FOUND;
			case "E2E_GAME_COMPLETED", "E2E_PAIR_HAS_VOTES" -> HttpStatus.CONFLICT;
			default -> HttpStatus.BAD_REQUEST;
		};
		return ResponseEntity.status(status)
			.cacheControl(CacheControl.noStore())
			.body(new ApiErrorResponse(exception.code(), exception.getMessage()));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiErrorResponse> handleMalformedBody() {
		return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
			.body(new ApiErrorResponse("E2E_INVALID_REQUEST", "요청 JSON을 확인해 주세요."));
	}
}
