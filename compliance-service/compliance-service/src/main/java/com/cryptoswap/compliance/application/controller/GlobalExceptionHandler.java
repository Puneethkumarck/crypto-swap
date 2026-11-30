package com.cryptoswap.compliance.application.controller;

import com.cryptoswap.compliance.api.model.ApiError;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler {

  static final String INVALID_REQUEST = "CSW-CMP-0001";
  static final String INTERNAL_ERROR = "CSW-CMP-0500";

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> handleInvalidRequest(MethodArgumentNotValidException exception) {
    var errors = new TreeMap<String, List<String>>();
    exception.getBindingResult().getFieldErrors().forEach(error -> errors
      .computeIfAbsent(error.getField(), field -> new ArrayList<>())
      .add(String.valueOf(error.getDefaultMessage())));
    errors.replaceAll((field, messages) -> messages.stream().sorted().toList());
    return badRequest("The request is invalid", new ApiError.Detail(null, Map.copyOf(errors)));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiError> handleUnreadableRequest(HttpMessageNotReadableException exception) {
    log.debug("Unreadable request: {}", exception.getMessage());
    return badRequest("The request body cannot be read", null);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
    // Spring's own request errors (unknown route, wrong method or media type) keep their 4xx status.
    if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
      var status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
      return ResponseEntity.status(status)
        .body(new ApiError(INVALID_REQUEST, status.name(), status.getReasonPhrase(), null));
    }
    log.error("Unexpected error", exception);
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    return ResponseEntity.status(status)
      .body(new ApiError(INTERNAL_ERROR, status.name(), "An unexpected error occurred", null));
  }

  private static ResponseEntity<ApiError> badRequest(String message, ApiError.@Nullable Detail details) {
    var status = HttpStatus.BAD_REQUEST;
    return ResponseEntity.status(status).body(new ApiError(INVALID_REQUEST, status.name(), message, details));
  }
}
