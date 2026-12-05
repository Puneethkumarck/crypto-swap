package com.cryptoswap.exchange.application.controller;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.ActionLinkNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.CreationPausedException;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.InternalException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.InvalidClientAddressException;
import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import com.cryptoswap.exchange.domain.exceptions.RecipientAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.exc.MismatchedInputException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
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

  // ADR-0027: the X-Client-IP header the ingress sets is not one IP address. The message never repeats the value.
  @ExceptionHandler(InvalidClientAddressException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidClientAddress(InvalidClientAddressException exception) {
    return refused(ErrorCodes.INVALID_REQUEST, exception);
  }

  @ExceptionHandler(InvalidIdempotencyKeyException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidIdempotencyKey(InvalidIdempotencyKeyException exception) {
    return refused(ErrorCodes.INVALID_REQUEST, exception);
  }

  @ExceptionHandler(InvalidAddressException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidAddress(InvalidAddressException exception) {
    return refused(switch (exception.role()) {
      case RECIPIENT -> ErrorCodes.INVALID_RECIPIENT_ADDRESS;
      case REFUND -> ErrorCodes.INVALID_REFUND_ADDRESS;
      case RETURN -> ErrorCodes.INVALID_RETURN_ADDRESS;
    }, exception);
  }

  @ExceptionHandler(RecipientAddressRefusedException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleRecipientAddressRefused(RecipientAddressRefusedException exception) {
    return refused(ErrorCodes.RECIPIENT_ADDRESS_REFUSED, exception);
  }

  @ExceptionHandler(IdempotencyException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
  ResponseEntity<ApiError> handleIdempotency(IdempotencyException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.IDEMPOTENCY_KEY_REUSED, message);
    return answer(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED, message);
  }

  @ExceptionHandler(ExchangeNotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ResponseEntity<ApiError> handleExchangeNotFound(ExchangeNotFoundException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.EXCHANGE_NOT_FOUND, message);
    return answer(HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND, message);
  }

  @ExceptionHandler(UnassignedDepositNotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ResponseEntity<ApiError> handleUnassignedDepositNotFound(UnassignedDepositNotFoundException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.UNASSIGNED_DEPOSIT_NOT_FOUND, message);
    return answer(HttpStatus.NOT_FOUND, ErrorCodes.UNASSIGNED_DEPOSIT_NOT_FOUND, message);
  }

  // Architecture standard: not eligible now. The deposit's Posting is not recorded, it was dropped, or a return
  // holds it or is done (#44).
  @ExceptionHandler(DepositNotReturnableException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleDepositNotReturnable(DepositNotReturnableException exception) {
    return conflict(ErrorCodes.DEPOSIT_NOT_RETURNABLE, exception);
  }

  @ExceptionHandler(DepositBelowNetworkFeeException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleDepositBelowNetworkFee(DepositBelowNetworkFeeException exception) {
    return refused(ErrorCodes.DEPOSIT_BELOW_NETWORK_FEE, exception);
  }

  // Architecture standard: not eligible now. An operator paused creation for the pair (#35); the Guest may
  // try again later.
  @ExceptionHandler(CreationPausedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleCreationPaused(CreationPausedException exception) {
    return conflict(ErrorCodes.CREATION_PAUSED, exception);
  }

  // Architecture standard: not eligible now. Too many creation attempts came from the Guest's address recently
  // (#46, ADR-0027); the Guest may try again once the window has passed.
  @ExceptionHandler(CreationRateLimitedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleCreationRateLimited(CreationRateLimitedException exception) {
    return conflict(ErrorCodes.CREATION_RATE_LIMITED, exception);
  }

  // Architecture standard: not eligible now. Too many Exchanges created from the Guest's address wait for a deposit
  // (#46, ADR-0027).
  @ExceptionHandler(TooManyOpenExchangesException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleTooManyOpenExchanges(TooManyOpenExchangesException exception) {
    return conflict(ErrorCodes.TOO_MANY_OPEN_EXCHANGES, exception);
  }

  // Architecture standard: not eligible now. No Deposit Address is free for the send Asset (#46); custody-service's
  // 409 CSW-CUS-0002, the one refusal of custody-service a Guest is told about.
  @ExceptionHandler(DepositAddressPoolEmptyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleDepositAddressPoolEmpty(DepositAddressPoolEmptyException exception) {
    return conflict(ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY, exception);
  }

  // Architecture standard: a conflicting concurrent change is a 409: two operators, or a Guest's two Refund Addresses
  // sent at the same moment (#31).
  @ExceptionHandler(ConcurrentChangeException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleConcurrentChange(ConcurrentChangeException exception) {
    return conflict(ErrorCodes.CONCURRENT_CHANGE, exception);
  }

  // ADR-0009: the action secret is not the Exchange's. The answer is the same whatever the Exchange's Stage, so a
  // caller without the secret learns nothing of it (#31).
  @ExceptionHandler(ActionSecretRefusedException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  ResponseEntity<ApiError> handleActionSecretRefused(ActionSecretRefusedException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.ACTION_SECRET_REFUSED, message);
    return answer(HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED, message);
  }

  // Architecture standard: not eligible now. The Exchange is not in Refund Pending, or its Refund Address is already
  // on file (#31).
  @ExceptionHandler(RefundAddressNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRefundAddressNotWanted(RefundAddressNotWantedException exception) {
    return conflict(ErrorCodes.REFUND_ADDRESS_NOT_WANTED, exception);
  }

  // Architecture standard: not eligible now. An operator's Refund Address came too late: the refund is requested or
  // being requested, or nothing will be refunded (#42).
  @ExceptionHandler(RefundAddressNotSettableException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRefundAddressNotSettable(RefundAddressNotSettableException exception) {
    return conflict(ErrorCodes.REFUND_ADDRESS_NOT_SETTABLE, exception);
  }

  // Architecture standard: not eligible now. The Exchange waits for no answer from the Guest, so a new action link
  // would be of no use (#43).
  @ExceptionHandler(ActionLinkNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleActionLinkNotWanted(ActionLinkNotWantedException exception) {
    return conflict(ErrorCodes.ACTION_LINK_NOT_WANTED, exception);
  }

  // ADR-0019, ADR-0028: the email vendor could not be reached for an operator's reissued link (#43). The operator may
  // send the same Idempotency-Key again; the body names no vendor and no address.
  @ExceptionHandler(EmailUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleEmailUnavailable(EmailUnavailableException exception) {
    log.error("The email vendor is unavailable code={} reason={}", ErrorCodes.EMAIL_UNAVAILABLE,
      exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.EMAIL_UNAVAILABLE, status.getReasonPhrase());
  }

  // Architecture standard: not eligible now. The Exchange is not in Awaiting Approval, its answer is on file, or the
  // deadline for it has passed (#32).
  @ExceptionHandler(ApprovalNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleApprovalNotWanted(ApprovalNotWantedException exception) {
    return conflict(ErrorCodes.APPROVAL_NOT_WANTED, exception);
  }

  // ADR-0019, #80, #36: a crypto-swap service the request needs is unavailable, or creation ran past its budget.
  // The caller may retry (a Guest with the same key); the body names no service and carries none of its text.
  @ExceptionHandler(DependencyUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleDependencyUnavailable(DependencyUnavailableException exception) {
    log.error("A dependency is unavailable code={} reason={}", ErrorCodes.SERVICE_UNAVAILABLE,
      exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.SERVICE_UNAVAILABLE, status.getReasonPhrase());
  }

  // A request body that breaks its constraints: each field at fault is named with its messages, sorted.
  @ExceptionHandler(MethodArgumentNotValidException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidBody(MethodArgumentNotValidException exception) {
    var errors = new TreeMap<String, List<String>>();
    exception.getBindingResult().getFieldErrors().forEach(error -> errors
      .computeIfAbsent(error.getField(), field -> new ArrayList<>())
      .add(String.valueOf(error.getDefaultMessage())));
    errors.replaceAll((field, messages) -> messages.stream().sorted().toList());
    log.info("Refused a request code={} fields={}", ErrorCodes.INVALID_REQUEST, errors.keySet());
    var status = HttpStatus.BAD_REQUEST;
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
      .body(apiErrors.of(ErrorCodes.INVALID_REQUEST, status, "The request is invalid", Map.copyOf(errors)));
  }

  // A request body that is not JSON, or names an Asset, side or field type the contract does not have.
  @ExceptionHandler(HttpMessageNotReadableException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException exception) {
    if (exception.getCause() instanceof MismatchedInputException mismatch && mismatch.getTargetType() == Asset.class) {
      log.info("Refused a request code={} reason=unknown Asset in the body", ErrorCodes.UNKNOWN_ASSET);
      return answer(HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
        "Unknown Asset; the Assets are BTC, ETH, USDT and USDC");
    }
    log.info("Refused a request code={} reason=unreadable body", ErrorCodes.INVALID_REQUEST);
    return answer(HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request body cannot be read");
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

  private ResponseEntity<ApiError> conflict(String code, RuntimeException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", code, message);
    return answer(HttpStatus.CONFLICT, code, message);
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
