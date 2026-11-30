package com.cryptoswap.venue.application.controller;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.application.controller.quote.UnknownAssetException;
import com.cryptoswap.venue.domain.quote.UnsupportedPairException;
import com.cryptoswap.venue.domain.quote.VenueUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Every error is written here, so none goes through the container's /error page, which the
// deny-by-default security chain refuses (ADR-0017).
@Slf4j
@RestControllerAdvice
class GlobalExceptionHandler {

  @ExceptionHandler(UnsupportedPairException.class)
  ResponseEntity<ApiError> handleUnsupportedPair(UnsupportedPairException exception) {
    return error(HttpStatus.BAD_REQUEST, ApiError.UNSUPPORTED_PAIR, String.valueOf(exception.getMessage()));
  }

  @ExceptionHandler(UnknownAssetException.class)
  ResponseEntity<ApiError> handleUnknownAsset(UnknownAssetException exception) {
    return error(HttpStatus.BAD_REQUEST, ApiError.UNKNOWN_ASSET, String.valueOf(exception.getMessage()));
  }

  // The cause stays in the log; the caller learns only that there is no quote.
  @ExceptionHandler(VenueUnavailableException.class)
  ResponseEntity<ApiError> handleVenueUnavailable(VenueUnavailableException exception) {
    log.warn("No quote, the Venue is unavailable: {}", exception.getMessage());
    return error(HttpStatus.SERVICE_UNAVAILABLE, ApiError.VENUE_UNAVAILABLE,
      HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
    // Spring's own request errors (missing parameter, unknown route, wrong method) keep their 4xx status.
    if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
      var status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
      return error(status, ApiError.INVALID_REQUEST, String.valueOf(errorResponse.getBody().getDetail()));
    }
    log.error("Unexpected error", exception);
    return error(HttpStatus.INTERNAL_SERVER_ERROR, ApiError.INTERNAL_ERROR,
      HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
  }

  private static ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
    return ResponseEntity.status(status).body(new ApiError(code, status.name(), message, null));
  }
}
