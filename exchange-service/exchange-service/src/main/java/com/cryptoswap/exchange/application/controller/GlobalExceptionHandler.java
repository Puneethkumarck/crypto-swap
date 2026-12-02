package com.cryptoswap.exchange.application.controller;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.InternalException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// Every error is written here, so none goes through the container's /error page, which the
// deny-by-default chain refuses. A Guest's mistake is a 400 with its own code (Architecture
// standard: validation and business rules); an unavailable Venue or venue-service a 503 the Guest
// may retry (ADR-0019); anything else a 500 that tells the caller only the reason phrase. @ResponseStatus on a
// handler only names its status for the OpenAPI document; the ResponseEntity sets it.
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
class GlobalExceptionHandler {

  private final ApiErrors apiErrors;

  @ExceptionHandler(UnsupportedPairException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleUnsupportedPair(UnsupportedPairException exception) {
    return refused(ErrorCodes.UNSUPPORTED_PAIR, exception);
  }

  @ExceptionHandler(InvalidAmountException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidAmount(InvalidAmountException exception) {
    return refused(ErrorCodes.INVALID_AMOUNT, exception);
  }

  @ExceptionHandler(TooManyDecimalsException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleTooManyDecimals(TooManyDecimalsException exception) {
    return refused(ErrorCodes.TOO_MANY_DECIMALS, exception);
  }

  @ExceptionHandler(BelowMinimumException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleBelowMinimum(BelowMinimumException exception) {
    return refused(ErrorCodes.BELOW_MINIMUM, exception);
  }

  @ExceptionHandler(AboveMaximumException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleAboveMaximum(AboveMaximumException exception) {
    return refused(ErrorCodes.ABOVE_MAXIMUM, exception);
  }

  // A query parameter that names no Asset or side of the contract.
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
    if (exception.getRequiredType() == Asset.class) {
      log.info("Refused a request code={} asset={}", ErrorCodes.UNKNOWN_ASSET, exception.getValue());
      return answer(HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
        "Unknown Asset %s; the Assets are BTC, ETH, USDT and USDC".formatted(exception.getValue()));
    }
    var message = "Parameter %s has an invalid value".formatted(exception.getName());
    log.info("Refused a request code={} reason={}", ErrorCodes.INVALID_REQUEST, message);
    return answer(HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, message);
  }

  // ADR-0019: the Venue is unavailable, or venue-service gave no answer or a 5xx (another crypto-swap
  // service is treated as a vendor); the Guest may retry later. The cause stays in the log; the
  // caller learns only that there are no terms now, and nothing of the Venue or venue-service.
  @ExceptionHandler({VenueUnavailableException.class, VenueServiceServerException.class})
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleVenueUnavailable(RuntimeException exception) {
    log.error("Unavailable code={} reason={}", ErrorCodes.VENUE_UNAVAILABLE, exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.VENUE_UNAVAILABLE, status.getReasonPhrase());
  }

  // Ours or venue-service's failure, never the Guest's: venue-service refusing the query (ADR-0019:
  // another service's 4xx is our bug, not a 400) or answering no usable quote.
  @ExceptionHandler(InternalException.class)
  @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
  ResponseEntity<ApiError> handleInternal(InternalException exception) {
    // The reason, venue-service's answer included, is on the ERROR line itself; the body never has it.
    log.error("Internal error code={} reason={}", ErrorCodes.INTERNAL_ERROR, exception.getMessage(), exception);
    return sanitised();
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
    // Spring's own request errors (missing parameter, unknown route, wrong method) keep their 4xx
    // status, each kind with its own code.
    if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
      var status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
      var code = codeOf(exception, status);
      var detail = String.valueOf(errorResponse.getBody().getDetail());
      log.info("Refused a request code={} status={} reason={}", code, status.value(), detail);
      return answer(status, code, detail);
    }
    return unexpected(exception);
  }

  private ResponseEntity<ApiError> unexpected(Exception exception) {
    log.error("Unexpected error code={}", ErrorCodes.INTERNAL_ERROR, exception);
    return sanitised();
  }

  private ResponseEntity<ApiError> sanitised() {
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    return answer(status, ErrorCodes.INTERNAL_ERROR, status.getReasonPhrase());
  }

  private ResponseEntity<ApiError> refused(String code, RuntimeException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", code, message);
    return answer(HttpStatus.BAD_REQUEST, code, message);
  }

  private static String codeOf(Exception exception, HttpStatus status) {
    return switch (exception) {
      case NoResourceFoundException _ -> ErrorCodes.ROUTE_NOT_FOUND;
      case HttpRequestMethodNotSupportedException _ -> ErrorCodes.METHOD_NOT_ALLOWED;
      case HttpMediaTypeNotAcceptableException _ -> ErrorCodes.NOT_ACCEPTABLE;
      default -> status == HttpStatus.BAD_REQUEST ? ErrorCodes.INVALID_REQUEST : ErrorCodes.REQUEST_NOT_SERVED;
    };
  }

  private ResponseEntity<ApiError> answer(HttpStatus status, String code, String message) {
    // The content type is set here, so that the body is written as JSON whatever the request's Accept
    // header: an error that cannot be written would go to the container's /error page, which the
    // security chain refuses.
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
      .body(apiErrors.of(code, status, message));
  }
}
