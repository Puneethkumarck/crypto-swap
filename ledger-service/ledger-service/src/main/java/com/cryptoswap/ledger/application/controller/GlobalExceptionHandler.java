package com.cryptoswap.ledger.application.controller;

import com.cryptoswap.ledger.api.model.ApiError;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
class GlobalExceptionHandler {

  private final ApiErrors apiErrors;

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> handleInvalidRequest(MethodArgumentNotValidException exception) {
    log.info("Invalid request: {}", exception.getMessage(), exception);
    var errors = new TreeMap<String, List<String>>();
    exception.getBindingResult().getFieldErrors().forEach(error -> errors
      .computeIfAbsent(error.getField(), field -> new ArrayList<>())
      .add(String.valueOf(error.getDefaultMessage())));
    errors.replaceAll((field, messages) -> messages.stream().sorted().toList());
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.copyOf(errors)));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiError> handleUnreadableRequest(HttpMessageNotReadableException exception) {
    log.info("Unreadable request: {}", exception.getMessage(), exception);
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request body cannot be read"));
  }

  // A query parameter or path variable breaks its constraint, such as a page size above the maximum.
  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ApiError> handleInvalidParameter(HandlerMethodValidationException exception) {
    log.info("Invalid request parameter: {}", exception.getMessage(), exception);
    var errors = new TreeMap<String, List<String>>();
    exception.getParameterValidationResults().forEach(result -> errors
      .computeIfAbsent(String.valueOf(result.getMethodParameter().getParameterName()), name -> new ArrayList<>())
      .addAll(result.getResolvableErrors().stream().map(error -> String.valueOf(error.getDefaultMessage())).toList()));
    errors.replaceAll((field, messages) -> messages.stream().sorted().toList());
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.copyOf(errors)));
  }

  // A query parameter or path variable cannot be read as its type, such as an Asset we do not support.
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiError> handleUnreadableParameter(MethodArgumentTypeMismatchException exception) {
    log.info("Unreadable request parameter: {}", exception.getMessage(), exception);
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.of(exception.getName(), List.of("has an unsupported value"))));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
    // Spring's own request errors (unknown route, wrong method or media type) keep their 4xx status.
    if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
      log.info("Request not served: {}", exception.getMessage(), exception);
      var status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
      return answer(status, apiErrors.of(codeOf(exception), status, status.getReasonPhrase()));
    }
    log.error("Unexpected error", exception);
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    return answer(status, apiErrors.of(ErrorCodes.INTERNAL_ERROR, status, status.getReasonPhrase()));
  }

  private static String codeOf(Exception exception) {
    return switch (exception) {
      case NoResourceFoundException _ -> ErrorCodes.ROUTE_NOT_FOUND;
      case HttpRequestMethodNotSupportedException _ -> ErrorCodes.METHOD_NOT_ALLOWED;
      case HttpMediaTypeNotSupportedException _ -> ErrorCodes.UNSUPPORTED_MEDIA_TYPE;
      default -> ErrorCodes.REQUEST_NOT_SERVED;
    };
  }

  private static ResponseEntity<ApiError> answer(HttpStatus status, ApiError error) {
    return ResponseEntity.status(status).body(error);
  }
}
