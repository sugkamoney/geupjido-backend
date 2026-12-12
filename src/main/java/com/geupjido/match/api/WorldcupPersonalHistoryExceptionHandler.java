package com.geupjido.match.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.geupjido.match.service.WorldcupPersonalHistoryInvalidRequestException;

@RestControllerAdvice(assignableTypes = WorldcupPersonalHistoryController.class)
public class WorldcupPersonalHistoryExceptionHandler {

	@ExceptionHandler(WorldcupPersonalHistoryInvalidRequestException.class)
	public ResponseEntity<ApiErrorResponse> handleInvalidRequest(
		WorldcupPersonalHistoryInvalidRequestException exception) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
			.body(new ApiErrorResponse("INVALID_REQUEST", exception.getMessage()));
	}
}
