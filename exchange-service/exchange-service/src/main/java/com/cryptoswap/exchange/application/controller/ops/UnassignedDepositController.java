package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RetryUnassignedPostingRequest;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.ops.mapper.UnassignedDepositMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositCommandHandler;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositQueryHandler;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositReturnService;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
class UnassignedDepositController {

  private static final String DEFAULT_SIZE = "20";

  private final UnassignedDepositQueryHandler queryHandler;
  private final UnassignedDepositReturnService returnService;
  private final UnassignedDepositCommandHandler commandHandler;
  private final UnassignedDepositMapper mapper;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.UNASSIGNED_DEPOSITS, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<UnassignedDepositResponse> unassignedDeposits(
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListUnassignedDepositsQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListUnassignedDepositsQuery.MAX_SIZE) int size) {
    var found = queryHandler.list(new ListUnassignedDepositsQuery(page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RETURN_UNASSIGNED_DEPOSIT, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  UnassignedDepositResponse returnUnassignedDeposit(@AuthenticationPrincipal Operator operator,
    @PathVariable UUID unassignedDepositId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody ReturnUnassignedDepositRequest request) {
    var deposit = returnService.requestReturn(unassignedDepositId,
      mapper.toReturnOrder(idempotencyKey, request, operator));
    return mapper.toResponse(deposit);
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RETRY_UNASSIGNED_POSTING, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  UnassignedDepositResponse retryUnassignedPosting(@AuthenticationPrincipal Operator operator,
    @PathVariable UUID unassignedDepositId, @OperatorIdempotencyKeyHeader String idempotencyKey,
    @Valid @RequestBody RetryUnassignedPostingRequest request) {
    var deposit = commandHandler.retryPosting(unassignedDepositId,
      mapper.toPostingRetryOrder(idempotencyKey, request, operator));
    return mapper.toResponse(deposit);
  }
}
