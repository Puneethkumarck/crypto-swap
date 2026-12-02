package com.cryptoswap.custody.application.controller;

import static com.cryptoswap.custody.application.controller.ErrorCodes.CHANGED_CONCURRENTLY;
import static com.cryptoswap.custody.application.controller.ErrorCodes.CUSTODY_VENDOR_UNAVAILABLE;
import static com.cryptoswap.custody.application.controller.ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY;
import static com.cryptoswap.custody.application.controller.ErrorCodes.EXCHANGE_HOLDS_ANOTHER_ASSET;
import static com.cryptoswap.custody.application.controller.ErrorCodes.INTERNAL_ERROR;
import static com.cryptoswap.custody.application.controller.ErrorCodes.INVALID_REQUEST;
import static com.cryptoswap.custody.application.controller.ErrorCodes.ROUTE_NOT_SUPPORTED;
import static com.cryptoswap.custody.application.controller.ErrorCodes.WEBHOOK_SIGNATURE_INVALID;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.InvalidWebhookException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.exceptions.WebhookSignatureException;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.exc.InvalidFormatException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  private final String errorDocsUrl;

  public GlobalExceptionHandler(@Value("${application.api.error-docs-url}") String errorDocsUrl) {
    this.errorDocsUrl = errorDocsUrl;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException e) {
    var errors = new TreeMap<String, List<String>>();
    e.getBindingResult().getFieldErrors().forEach(error -> errors
      .computeIfAbsent(error.getField(), field -> new ArrayList<>())
      .add(String.valueOf(error.getDefaultMessage())));
    errors.replaceAll((field, messages) -> messages.stream().sorted().toList());
    return clientError(HttpStatus.BAD_REQUEST, INVALID_REQUEST, "The request is not valid", errors, e);
  }

  // A value Jackson cannot convert (an unsupported Asset) names its field; malformed JSON names none.
  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiError> unreadableBody(HttpMessageNotReadableException e) {
    if (e.getMostSpecificCause() instanceof InvalidFormatException invalid && !invalid.getPath().isEmpty()) {
      return clientError(HttpStatus.BAD_REQUEST, INVALID_REQUEST, "The request is not valid",
        Map.of(fieldOf(invalid), List.of("is not a supported value: " + invalid.getValue())), e);
    }
    return clientError(HttpStatus.BAD_REQUEST, INVALID_REQUEST,
      "The request body could not be read; check that every Asset is one of BTC, ETH, USDT_ERC20, USDC_ERC20",
      Map.of(), e);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiError> invalidPathOrParameter(MethodArgumentTypeMismatchException e) {
    return clientError(HttpStatus.BAD_REQUEST, INVALID_REQUEST, "The request is not valid",
      Map.of(e.getName(), List.of("is not a supported value: " + e.getValue())), e);
  }

  @ExceptionHandler(DepositAddressPoolEmptyException.class)
  ResponseEntity<ApiError> poolEmpty(DepositAddressPoolEmptyException e) {
    return clientError(HttpStatus.CONFLICT, DEPOSIT_ADDRESS_POOL_EMPTY, String.valueOf(e.getMessage()), Map.of(), e);
  }

  @ExceptionHandler(IdempotencyException.class)
  ResponseEntity<ApiError> idempotencyKeyReused(IdempotencyException e) {
    return clientError(HttpStatus.UNPROCESSABLE_CONTENT, EXCHANGE_HOLDS_ANOTHER_ASSET, String.valueOf(e.getMessage()),
      Map.of(),
      e);
  }

  // ADR-0012: an unsigned or forged webhook is refused before anything is fetched or recorded.
  @ExceptionHandler(WebhookSignatureException.class)
  ResponseEntity<ApiError> webhookSignatureInvalid(WebhookSignatureException e) {
    return clientError(HttpStatus.UNAUTHORIZED, WEBHOOK_SIGNATURE_INVALID,
      "The webhook's signature is missing or not valid", Map.of(), e);
  }

  @ExceptionHandler(InvalidWebhookException.class)
  ResponseEntity<ApiError> invalidWebhook(InvalidWebhookException e) {
    return clientError(HttpStatus.BAD_REQUEST, INVALID_REQUEST, String.valueOf(e.getMessage()), Map.of(), e);
  }

  // A change that lost the race on its record's version, such as a webhook a concurrent one got to
  // first. Nothing of it was saved, and the caller may send it again.
  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ApiError> changedConcurrently(OptimisticLockingFailureException e) {
    return clientError(HttpStatus.CONFLICT, CHANGED_CONCURRENTLY, "The record was changed by another request; try "
      + "again", Map.of(), e);
  }

  @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class,
    HttpMediaTypeNotSupportedException.class})
  ResponseEntity<ApiError> routeNotSupported(Exception e) {
    var status = e instanceof ErrorResponse response
      ? response.getStatusCode()
      : HttpStatus.BAD_REQUEST;
    return clientError(status, ROUTE_NOT_SUPPORTED, "This route does not support the request", Map.of(), e);
  }

  // ADR-0019: the custody vendor is down, slow or failing, or sent an answer we cannot use. The
  // caller may retry; the body names no vendor and carries none of its text.
  @ExceptionHandler({WalletServerException.class, WalletResponseException.class})
  ResponseEntity<ApiError> custodyVendorUnavailable(RuntimeException e) {
    log.error("Custody vendor unavailable", e);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return ResponseEntity.status(status).body(apiError(CUSTODY_VENDOR_UNAVAILABLE, status,
      "A service custody-service depends on is unavailable; try again later", Map.of()));
  }

  // Internal failures, and a vendor that refuses our own configuration (ADR-0019): the caller
  // learns only that it failed (no vendor detail).
  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> internalError(Exception e) {
    log.error("Request failed", e);
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    return ResponseEntity.status(status)
      .body(apiError(INTERNAL_ERROR, status, status.getReasonPhrase(), Map.of()));
  }

  private static String fieldOf(InvalidFormatException invalid) {
    return invalid.getPath().stream()
      .map(reference -> reference.getPropertyName() != null
        ? reference.getPropertyName()
        : String.valueOf(reference.getIndex()))
      .collect(Collectors.joining("."));
  }

  private ResponseEntity<ApiError> clientError(HttpStatusCode status, String code, String message,
    Map<String, List<String>> errors, Exception e) {
    log.info("Request refused status={} code={} reason={}", status.value(), code, e.getMessage());
    return ResponseEntity.status(status).body(apiError(code, status, message, errors));
  }

  private ApiError apiError(String code, HttpStatusCode status, String message, Map<String, List<String>> errors) {
    var reason = status instanceof HttpStatus known ? known.getReasonPhrase() : String.valueOf(status.value());
    return new ApiError(code, reason, message, new ApiError.Detail(errorDocsUrl + "/" + code, errors));
  }
}
