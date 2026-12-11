package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.ExtraDepositCloseRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositRetryRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositReturnRequest;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsExchangeMapper;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositReturnService;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class ExtraDepositController {

  private final ExtraDepositReturnService service;
  private final OpsExchangeMapper mapper;
  private final OpsMapper opsMapper;

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RETURN_EXTRA_DEPOSIT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse returnExtraDeposit(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable UUID depositId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody ExtraDepositReturnRequest request) {
    var exchange = service.orderReturn(exchangeId, depositId, idempotencyKey, request.destinationAddress(),
      request.reason(), opsMapper.toUserDetails(operator));
    return responseOf(exchange, depositId);
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.CLOSE_EXTRA_DEPOSIT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse closeExtraDeposit(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable UUID depositId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody ExtraDepositCloseRequest request) {
    var exchange = service.orderClose(exchangeId, depositId, idempotencyKey, request.reason(),
      opsMapper.toUserDetails(operator));
    return responseOf(exchange, depositId);
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RETRY_EXTRA_DEPOSIT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse retryExtraDeposit(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable UUID depositId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody ExtraDepositRetryRequest request) {
    var exchange = service.orderRetry(exchangeId, depositId, idempotencyKey, request.reason(),
      opsMapper.toUserDetails(operator));
    return responseOf(exchange, depositId);
  }

  private OpsExtraDepositResponse responseOf(Exchange exchange, UUID depositId) {
    return mapper.toResponse(exchange.extraDepositById(depositId)
      .orElseThrow(() -> ExtraDepositNotFoundException.of(exchange.publicId(), depositId)));
  }
}
