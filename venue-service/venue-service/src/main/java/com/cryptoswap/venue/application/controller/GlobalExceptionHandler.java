package com.cryptoswap.venue.application.controller;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// Every error is written here, so none goes through the container's /error page, which the
// deny-by-default security chain refuses (ADR-0017). Client errors are logged at INFO, server
// errors at ERROR with the exception; a 5xx tells the caller only its reason phrase.
@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler {

  private final String errorDocsUrl;

  GlobalExceptionHandler(@Value("${application.api.error-docs-url}") String errorDocsUrl) {
    this.errorDocsUrl = errorDocsUrl;
  }

  @ExceptionHandler(UnsupportedPairException.class)
  ResponseEntity<ApiError> handleUnsupportedPair(UnsupportedPairException exception) {
    log.info("Refused a quote code={} reason={}", ErrorCodes.UNSUPPORTED_PAIR, exception.getMessage());
    return error(HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR, String.valueOf(exception.getMessage()));
  }

  // A query parameter that names no Asset of the contract.
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
    if (exception.getRequiredType() == Asset.class) {
      log.info("Refused a quote code={} asset={}", ErrorCodes.UNKNOWN_ASSET, exception.getValue());
      return error(HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET, "Unknown Asset " + exception.getValue());
    }
    var message = "Parameter %s has an invalid value".formatted(exception.getName());
    log.info("Refused a request code={} reason={}", ErrorCodes.INVALID_REQUEST, message);
    return error(HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, message);
  }

  // ADR-0019: the caller may retry later. The cause stays in the log; the caller learns only that
  // there is no quote, and nothing of the vendor.
  @ExceptionHandler(VenueUnavailableException.class)
  ResponseEntity<ApiError> handleVenueUnavailable(VenueUnavailableException exception) {
    log.error("No answer, the Venue is unavailable code={}", ErrorCodes.VENUE_UNAVAILABLE, exception);
    return error(HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.VENUE_UNAVAILABLE,
      HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
  }

  // ADR-0019: the Venue refused a request built from our configuration. That is our fault, never the
  // caller's, so a sanitised 500; the Venue's answer is the logged cause.
  @ExceptionHandler(VenueRefusedException.class)
  ResponseEntity<ApiError> handleVenueRefused(VenueRefusedException exception) {
    log.error("No answer, the Venue refused our request code={}", ErrorCodes.INTERNAL_ERROR, exception);
    return error(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
      HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
    // Spring's own request errors (missing parameter, unknown route, wrong method) keep their 4xx
    // status, each kind with its own code.
    if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
      return handleRequestError(errorResponse);
    }
    log.error("Unexpected error code={}", ErrorCodes.INTERNAL_ERROR, exception);
    return error(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
      HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
  }

  private ResponseEntity<ApiError> handleRequestError(ErrorResponse errorResponse) {
    var status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
    var detail = String.valueOf(errorResponse.getBody().getDetail());
    var code = switch (status) {
      case NOT_FOUND -> ErrorCodes.NO_SUCH_ROUTE;
      case METHOD_NOT_ALLOWED -> ErrorCodes.METHOD_NOT_ALLOWED;
      default -> ErrorCodes.INVALID_REQUEST;
    };
    log.info("Refused a request code={} status={} reason={}", code, status.value(), detail);
    return error(status, code, detail);
  }

  private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
    var details = new ApiError.Detail(errorDocsUrl + "/" + code, Map.of());
    return ResponseEntity.status(status).body(new ApiError(code, status.getReasonPhrase(), message, details));
  }
}
