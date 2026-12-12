package com.cryptoswap.exchange.application.controller;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.ActionLinkNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.CooldownReviewNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.CreationPausedException;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.exchange.domain.exceptions.DepositBelowNetworkFeeException;
import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.EmailUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.HeldRefundAddressNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.InternalException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.InvalidClientAddressException;
import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import com.cryptoswap.exchange.domain.exceptions.PostingRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.RecipientAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.RecoveryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ReportNotDueException;
import com.cryptoswap.exchange.domain.exceptions.ReportTimeInFutureException;
import com.cryptoswap.exchange.domain.exceptions.RescreenNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.ReturnDestinationRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffActionNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.WriteOffNotFoundException;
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

  @ExceptionHandler(InvalidClientAddressException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleInvalidClientAddress(InvalidClientAddressException exception) {
    return refused(ErrorCodes.INVALID_REQUEST, exception);
  }

  @ExceptionHandler(ReportTimeInFutureException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleReportTimeInFuture(ReportTimeInFutureException exception) {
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

  @ExceptionHandler(RefundAddressRefusedException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleRefundAddressRefused(RefundAddressRefusedException exception) {
    return refused(ErrorCodes.REFUND_ADDRESS_REFUSED, exception);
  }

  @ExceptionHandler(ReturnDestinationRefusedException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ResponseEntity<ApiError> handleReturnDestinationRefused(ReturnDestinationRefusedException exception) {
    return refused(ErrorCodes.RETURN_DESTINATION_REFUSED, exception);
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

  @ExceptionHandler(WriteOffNotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ResponseEntity<ApiError> handleWriteOffNotFound(WriteOffNotFoundException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.WRITE_OFF_NOT_FOUND, message);
    return answer(HttpStatus.NOT_FOUND, ErrorCodes.WRITE_OFF_NOT_FOUND, message);
  }

  @ExceptionHandler(WriteOffActionNotOfferedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleWriteOffActionNotOffered(WriteOffActionNotOfferedException exception) {
    return conflict(ErrorCodes.WRITE_OFF_ACTION_NOT_OFFERED, exception);
  }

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

  @ExceptionHandler(CreationPausedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleCreationPaused(CreationPausedException exception) {
    return conflict(ErrorCodes.CREATION_PAUSED, exception);
  }

  @ExceptionHandler(CreationRateLimitedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleCreationRateLimited(CreationRateLimitedException exception) {
    return conflict(ErrorCodes.CREATION_RATE_LIMITED, exception);
  }

  @ExceptionHandler(TooManyOpenExchangesException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleTooManyOpenExchanges(TooManyOpenExchangesException exception) {
    return conflict(ErrorCodes.TOO_MANY_OPEN_EXCHANGES, exception);
  }

  @ExceptionHandler(DepositAddressPoolEmptyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleDepositAddressPoolEmpty(DepositAddressPoolEmptyException exception) {
    return conflict(ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY, exception);
  }

  @ExceptionHandler(ConcurrentChangeException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleConcurrentChange(ConcurrentChangeException exception) {
    return conflict(ErrorCodes.CONCURRENT_CHANGE, exception);
  }

  @ExceptionHandler(ActionSecretRefusedException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  ResponseEntity<ApiError> handleActionSecretRefused(ActionSecretRefusedException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.ACTION_SECRET_REFUSED, message);
    return answer(HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED, message);
  }

  @ExceptionHandler(HeldRefundAddressNotOpenException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleHeldRefundAddressNotOpen(HeldRefundAddressNotOpenException exception) {
    return conflict(ErrorCodes.HELD_REFUND_ADDRESS_NOT_OPEN, exception);
  }

  @ExceptionHandler(RefundAddressNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRefundAddressNotWanted(RefundAddressNotWantedException exception) {
    return conflict(ErrorCodes.REFUND_ADDRESS_NOT_WANTED, exception);
  }

  @ExceptionHandler(RefundAddressNotSettableException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRefundAddressNotSettable(RefundAddressNotSettableException exception) {
    return conflict(ErrorCodes.REFUND_ADDRESS_NOT_SETTABLE, exception);
  }

  @ExceptionHandler(ReviewNotOpenException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleReviewNotOpen(ReviewNotOpenException exception) {
    return conflict(ErrorCodes.REVIEW_NOT_OPEN, exception);
  }

  @ExceptionHandler(RecoveryNotOfferedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRecoveryNotOffered(RecoveryNotOfferedException exception) {
    return conflict(ErrorCodes.RECOVERY_NOT_OFFERED, exception);
  }

  @ExceptionHandler(ExtraDepositNotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ResponseEntity<ApiError> handleExtraDepositNotFound(ExtraDepositNotFoundException exception) {
    var message = String.valueOf(exception.getMessage());
    log.info("Refused a request code={} reason={}", ErrorCodes.EXTRA_DEPOSIT_NOT_FOUND, message);
    return answer(HttpStatus.NOT_FOUND, ErrorCodes.EXTRA_DEPOSIT_NOT_FOUND, message);
  }

  @ExceptionHandler(ExtraDepositNotActionableException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleExtraDepositNotActionable(ExtraDepositNotActionableException exception) {
    return conflict(ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE, exception);
  }

  @ExceptionHandler(ExtraDepositRetryNotOfferedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleExtraDepositRetryNotOffered(ExtraDepositRetryNotOfferedException exception) {
    return conflict(ErrorCodes.EXTRA_DEPOSIT_RETRY_NOT_OFFERED, exception);
  }

  @ExceptionHandler(CooldownReviewNotOpenException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleCooldownReviewNotOpen(CooldownReviewNotOpenException exception) {
    return conflict(ErrorCodes.COOLDOWN_REVIEW_NOT_OPEN, exception);
  }

  @ExceptionHandler(RescreenNotOfferedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleRescreenNotOffered(RescreenNotOfferedException exception) {
    return conflict(ErrorCodes.RESCREEN_NOT_OFFERED, exception);
  }

  @ExceptionHandler(ReportNotDueException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleReportNotDue(ReportNotDueException exception) {
    return conflict(ErrorCodes.REPORT_NOT_DUE, exception);
  }

  @ExceptionHandler(PostingRetryNotOfferedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handlePostingRetryNotOffered(PostingRetryNotOfferedException exception) {
    return conflict(ErrorCodes.POSTING_RETRY_NOT_OFFERED, exception);
  }

  @ExceptionHandler(ActionLinkNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleActionLinkNotWanted(ActionLinkNotWantedException exception) {
    return conflict(ErrorCodes.ACTION_LINK_NOT_WANTED, exception);
  }

  @ExceptionHandler(EmailUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleEmailUnavailable(EmailUnavailableException exception) {
    log.error("The email vendor is unavailable code={} reason={}", ErrorCodes.EMAIL_UNAVAILABLE,
      exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.EMAIL_UNAVAILABLE, status.getReasonPhrase());
  }

  @ExceptionHandler(ApprovalNotWantedException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ResponseEntity<ApiError> handleApprovalNotWanted(ApprovalNotWantedException exception) {
    return conflict(ErrorCodes.APPROVAL_NOT_WANTED, exception);
  }

  @ExceptionHandler(DependencyUnavailableException.class)
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleDependencyUnavailable(DependencyUnavailableException exception) {
    log.error("A dependency is unavailable code={} reason={}", ErrorCodes.SERVICE_UNAVAILABLE,
      exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.SERVICE_UNAVAILABLE, status.getReasonPhrase());
  }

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

  @ExceptionHandler({VenueUnavailableException.class, VenueServiceServerException.class})
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  ResponseEntity<ApiError> handleVenueUnavailable(RuntimeException exception) {
    log.error("Unavailable code={} reason={}", ErrorCodes.VENUE_UNAVAILABLE, exception.getMessage(), exception);
    var status = HttpStatus.SERVICE_UNAVAILABLE;
    return answer(status, ErrorCodes.VENUE_UNAVAILABLE, status.getReasonPhrase());
  }

  @ExceptionHandler(InternalException.class)
  @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
  ResponseEntity<ApiError> handleInternal(InternalException exception) {
    log.error("Internal error code={} reason={}", ErrorCodes.INTERNAL_ERROR, exception.getMessage(), exception);
    return sanitised();
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> handleUnexpected(Exception exception) {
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
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
      .body(apiErrors.of(code, status, message));
  }
}
