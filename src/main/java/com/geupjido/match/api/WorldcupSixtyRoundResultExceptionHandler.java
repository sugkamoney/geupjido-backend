package com.geupjido.match.api;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.geupjido.match.service.WorldcupSixtyRoundResultNotFoundException;
import com.geupjido.match.service.WorldcupSixtyRoundResultNotReadyException;

@RestControllerAdvice(assignableTypes = WorldcupSixtyRoundResultController.class)
public class WorldcupSixtyRoundResultExceptionHandler {

	@ExceptionHandler(WorldcupSixtyRoundResultNotFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNotFound(
		WorldcupSixtyRoundResultNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore())
			.body(new ApiErrorResponse("RESULT_NOT_FOUND", exception.getMessage()));
	}

	@ExceptionHandler(WorldcupSixtyRoundResultNotReadyException.class)
	public ResponseEntity<ApiErrorResponse> handleNotReady(
		WorldcupSixtyRoundResultNotReadyException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
			.body(new ApiErrorResponse("RESULT_NOT_READY", exception.getMessage()));
	}
}
