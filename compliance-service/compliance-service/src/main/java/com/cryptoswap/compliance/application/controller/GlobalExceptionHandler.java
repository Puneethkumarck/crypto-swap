package com.cryptoswap.compliance.application.controller;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.domain.exceptions.IdempotencyException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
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

  // A path variable of the wrong type, such as an Exchange ID that is not a UUID.
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiError> handleInvalidPathVariable(MethodArgumentTypeMismatchException exception) {
    log.info("Invalid path variable: {}", exception.getMessage(), exception);
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.of(exception.getName(), List.of("is not a valid value"))));
  }

  @ExceptionHandler(MissingRequestHeaderException.class)
  ResponseEntity<ApiError> handleMissingHeader(MissingRequestHeaderException exception) {
    log.info("Missing header: {}", exception.getMessage(), exception);
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.of(exception.getHeaderName(), List.of("is required"))));
  }

  // Method validation: a header that breaks its constraints, such as an Idempotency-Key of the wrong length, and the
  // body's field errors that come with it, each keyed as MethodArgumentNotValidException keys them.
  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ApiError> handleInvalidParameter(HandlerMethodValidationException exception) {
    log.info("Invalid parameter: {}", exception.getMessage(), exception);
    var errors = new TreeMap<String, List<String>>();
    exception.getParameterValidationResults().forEach(result -> {
      if (result instanceof ParameterErrors body) {
        body.getFieldErrors().forEach(error -> errors.computeIfAbsent(error.getField(), field -> new ArrayList<>())
          .add(String.valueOf(error.getDefaultMessage())));
      } else {
        result.getResolvableErrors().forEach(error -> errors
          .computeIfAbsent(nameOf(result.getMethodParameter()), name -> new ArrayList<>())
          .add(String.valueOf(error.getDefaultMessage())));
      }
    });
    errors.replaceAll((name, messages) -> messages.stream().sorted().toList());
    return answer(HttpStatus.BAD_REQUEST, apiErrors.of(ErrorCodes.INVALID_REQUEST, HttpStatus.BAD_REQUEST,
      "The request is invalid", Map.copyOf(errors)));
  }

  // The Architecture standard: the same idempotency key with a different payload is answered 422.
  @ExceptionHandler(IdempotencyException.class)
  ResponseEntity<ApiError> handleReusedIdempotencyKey(IdempotencyException exception) {
    log.info("Idempotency key reused: {}", exception.getMessage(), exception);
    var status = HttpStatus.UNPROCESSABLE_CONTENT;
    return answer(status, apiErrors.of(ErrorCodes.IDEMPOTENCY_KEY_REUSED, status,
      String.valueOf(exception.getMessage())));
  }

  // ADR-0019: our own configuration was refused by the vendor; the body names no vendor and carries no vendor text.
  @ExceptionHandler(ScreeningProviderClientException.class)
  ResponseEntity<ApiError> handleScreeningProviderRefusal(ScreeningProviderClientException exception) {
    log.error("Screening provider refused our request", exception);
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    return answer(status, apiErrors.of(ErrorCodes.SCREENING_PROVIDER_REFUSED, status, status.getReasonPhrase()));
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

  private static String nameOf(MethodParameter parameter) {
    var header = parameter.getParameterAnnotation(RequestHeader.class);
    if (header != null) {
      return header.name().isEmpty() ? header.value() : header.name();
    }
    return String.valueOf(parameter.getParameterName());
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
