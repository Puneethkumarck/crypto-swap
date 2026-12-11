package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.CooldownDepositReportRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositRescreenRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositReviewRequest;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsExchangeMapper;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.CooldownDepositReviewService;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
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
class CooldownDepositController {

  private final CooldownDepositReviewService service;
  private final OpsExchangeMapper mapper;
  private final OpsMapper opsMapper;

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse decideReview(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable String transferId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody CooldownDepositReviewRequest request) {
    var exchange = service.decide(exchangeId, transferId, idempotencyKey,
      CooldownReviewAction.Kind.valueOf(request.outcome().name()), request.reason(),
      opsMapper.toUserDetails(operator));
    return responseOf(exchange, transferId);
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RESCREEN_COOLDOWN_DEPOSIT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse rescreen(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable String transferId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody CooldownDepositRescreenRequest request) {
    var exchange = service.rescreen(exchangeId, transferId, idempotencyKey, request.reason(),
      opsMapper.toUserDetails(operator));
    return responseOf(exchange, transferId);
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.COOLDOWN_DEPOSIT_REPORT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExtraDepositResponse recordReport(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @PathVariable String transferId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody CooldownDepositReportRequest request) {
    var exchange = service.recordReport(exchangeId, transferId, idempotencyKey, request.madeAt(), request.reason(),
      opsMapper.toUserDetails(operator));
    return responseOf(exchange, transferId);
  }

  private OpsExtraDepositResponse responseOf(Exchange exchange, String transferId) {
    return mapper.toResponse(exchange.cooldownDepositOf(transferId)
      .orElseThrow(() -> ExtraDepositNotFoundException.ofTransfer(exchange.publicId(), transferId)));
  }
}
