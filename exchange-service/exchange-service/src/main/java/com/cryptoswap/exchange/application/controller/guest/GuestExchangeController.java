package com.cryptoswap.exchange.application.controller.guest;

import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.RefundAddressRequest;
import com.cryptoswap.exchange.application.config.ExchangeProperties;
import com.cryptoswap.exchange.application.controller.guest.argumentresolver.ClientAddressHeader;
import com.cryptoswap.exchange.application.controller.guest.argumentresolver.IdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.guest.mapper.GuestMapper;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.ApprovalService;
import com.cryptoswap.exchange.domain.exchange.ExchangeCreationService;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.RefundAddressService;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import java.time.Duration;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.WebAsyncTask;

// Public routes for Guests (ADR-0012): create an Exchange with no account, read it by Exchange ID, and give the Refund
// Address it waits for in Refund Pending (#31).
// A creation asks venue-service, custody-service and compliance-service in turn, so it answers within
// the creation budget whatever they do: past it, the Guest gets the retryable 503 rather than their
// client's own timeout (Tomcat checks the budget once a second). Work still in flight may finish and
// record the Exchange; the Guest's retry with the same key then returns it. A new Exchange answers
// 201, a replayed creation 200.
@RestController
class GuestExchangeController {

  private final ExchangeCreationService creationService;
  private final ExchangeQueryHandler queryHandler;
  private final RefundAddressService refundAddressService;
  private final ApprovalService approvalService;
  private final GuestMapper mapper;
  private final Duration creationTimeout;

  GuestExchangeController(ExchangeCreationService creationService, ExchangeQueryHandler queryHandler,
    RefundAddressService refundAddressService, ApprovalService approvalService, GuestMapper mapper,
    ExchangeProperties properties) {
    this.creationService = creationService;
    this.queryHandler = queryHandler;
    this.refundAddressService = refundAddressService;
    this.approvalService = approvalService;
    this.mapper = mapper;
    this.creationTimeout = properties.creationTimeout();
  }

  @PostMapping(path = GuestRoutes.EXCHANGES, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  WebAsyncTask<ResponseEntity<ExchangeResponse>> createExchange(
    @IdempotencyKeyHeader IdempotencyKey idempotencyKey,
    @ClientAddressHeader ClientAddress from,
    @Valid @RequestBody CreateExchangeRequest request) {
    var command = mapper.toCommand(idempotencyKey, request);
    var task = new WebAsyncTask<>(creationTimeout.toMillis(), () -> {
      var outcome = creationService.create(command, from);
      return ResponseEntity.status(outcome.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(mapper.toResponse(outcome.exchange()));
    });
    task.onTimeout(() -> {
      throw DependencyUnavailableException.noAnswerWithin(creationTimeout);
    });
    return task;
  }

  @GetMapping(path = GuestRoutes.EXCHANGE, produces = MediaType.APPLICATION_JSON_VALUE)
  ExchangeResponse exchange(@PathVariable UUID exchangeId) {
    return mapper.toResponse(queryHandler.get(exchangeId));
  }

  // Gives the Refund Address an Exchange in Refund Pending waits for (#31), proven by the action secret; answers the
  // Exchange as read, with its refund under way. The address starts the refund, so it takes an Idempotency-Key, as a
  // creation does: a retry with the same key and address answers the Exchange as it is (Architecture standard).
  @PostMapping(path = GuestRoutes.REFUND_ADDRESS, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ExchangeResponse giveRefundAddress(@PathVariable UUID exchangeId, @IdempotencyKeyHeader IdempotencyKey idempotencyKey,
    @Valid @RequestBody RefundAddressRequest request) {
    return mapper.toResponse(
      refundAddressService.give(exchangeId, request.refundAddress(), request.actionSecret(), idempotencyKey));
  }

  // Answers the new Estimate an Exchange in Awaiting Approval waits on (#32), proven by the action secret; answers the
  // Exchange as read, with the answer on file. The answer sweeps or refunds the deposit, so it takes an
  // Idempotency-Key: a retry with the same key and answer answers the Exchange as it is (Architecture standard).
  @PostMapping(path = GuestRoutes.APPROVAL, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ExchangeResponse answerApproval(@PathVariable UUID exchangeId, @IdempotencyKeyHeader IdempotencyKey idempotencyKey,
    @Valid @RequestBody ApprovalRequest request) {
    return mapper.toResponse(approvalService.answer(exchangeId, mapper.toDomain(request.answer()),
      request.actionSecret(), idempotencyKey));
  }
}
