package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.WriteOffOrderRequest;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.ops.mapper.WriteOffMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import com.cryptoswap.exchange.domain.writeoff.WriteOffQueryHandler;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import com.cryptoswap.exchange.domain.writeoff.model.query.ListWriteOffsQuery;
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
class WriteOffController {

  private static final String DEFAULT_SIZE = "20";

  private final WriteOffQueryHandler queryHandler;
  private final WriteOffCommandHandler commandHandler;
  private final WriteOffMapper mapper;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.WRITE_OFFS, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<WriteOffResponse> writeOffs(
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListWriteOffsQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListWriteOffsQuery.MAX_SIZE) int size) {
    var found = queryHandler.list(new ListWriteOffsQuery(page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.APPROVE_WRITE_OFF, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  WriteOffResponse approveWriteOff(@AuthenticationPrincipal Operator operator, @PathVariable UUID writeOffId,
    @OperatorIdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody WriteOffOrderRequest request) {
    return mapper.toResponse(commandHandler.approve(writeOffId,
      mapper.toOrder(idempotencyKey, WriteOffAction.APPROVE, request, operator)));
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.REJECT_WRITE_OFF, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  WriteOffResponse rejectWriteOff(@AuthenticationPrincipal Operator operator, @PathVariable UUID writeOffId,
    @OperatorIdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody WriteOffOrderRequest request) {
    return mapper.toResponse(commandHandler.reject(writeOffId,
      mapper.toOrder(idempotencyKey, WriteOffAction.REJECT, request, operator)));
  }

  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.RETRY_WRITE_OFF_POSTING, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  WriteOffResponse retryWriteOffPosting(@AuthenticationPrincipal Operator operator, @PathVariable UUID writeOffId,
    @OperatorIdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody WriteOffOrderRequest request) {
    return mapper.toResponse(commandHandler.retryPosting(writeOffId,
      mapper.toOrder(idempotencyKey, WriteOffAction.RETRY, request, operator)));
  }
}
