package com.geupjido.match.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.geupjido.match.service.WorldcupThirtyRoundResultNotFoundException;
import com.geupjido.match.service.WorldcupThirtyRoundResultNotReadyException;

@RestControllerAdvice(assignableTypes = WorldcupThirtyRoundResultController.class)
public class WorldcupThirtyRoundResultExceptionHandler {

	@ExceptionHandler(WorldcupThirtyRoundResultNotFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNotFound(
		WorldcupThirtyRoundResultNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
			.body(new ApiErrorResponse("RESULT_NOT_FOUND", exception.getMessage()));
	}

	@ExceptionHandler(WorldcupThirtyRoundResultNotReadyException.class)
	public ResponseEntity<ApiErrorResponse> handleNotReady(
		WorldcupThirtyRoundResultNotReadyException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
			.body(new ApiErrorResponse("RESULT_NOT_READY", exception.getMessage()));
	}
}
