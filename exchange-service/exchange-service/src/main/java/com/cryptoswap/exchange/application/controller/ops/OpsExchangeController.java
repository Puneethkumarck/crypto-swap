package com.cryptoswap.exchange.application.controller.ops;

import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyHeader;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsExchangeMapper;
import com.cryptoswap.exchange.application.controller.ops.mapper.OpsMapper;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.application.security.Roles;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.OperatorRefundAddressService;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.exchange.model.query.ListPostingsQuery;
import com.cryptoswap.exchange.domain.notice.ActionLinkReissueService;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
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

// The Ops Console routes that find an Exchange and show where its coins are (#36; #3, stories 71 and 72): the
// search, one Exchange with its Stage history and deposit, and its Postings and compliance record as ledger-service
// and compliance-service hold them, and an operator's Refund Address for a Guest who cannot give one (#42). The
// operator actions on an Exchange are read through OperatorActionController
// with subject type EXCHANGE. Reads record no operator action. A page or value out of bounds is refused with 400
// rather than clamped (Architecture standard).
@RestController
@RequiredArgsConstructor
class OpsExchangeController {

  // ListExchangesQuery.DEFAULT_SIZE and ListPostingsQuery.DEFAULT_SIZE, as the text an annotation needs.
  private static final String DEFAULT_SIZE = "20";
  // At least one character that is not white space as String.isBlank sees it, so the query never refuses what the
  // validation let through.
  private static final String NOT_BLANK = "(?s).*\\P{javaWhitespace}.*";

  private final ExchangeQueryHandler queryHandler;
  private final OperatorRefundAddressService refundAddressService;
  private final OpsExchangeMapper mapper;
  private final OpsMapper opsMapper;
  private final ActionLinkReissueService actionLinkReissueService;

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.EXCHANGES, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<OpsExchangeSummaryResponse> exchanges(
    @RequestParam(required = false) @Nullable UUID exchangeId,
    @RequestParam(required = false) @Nullable ExchangeStatus status,
    @RequestParam(required = false) @Size(min = 1, max = ListExchangesQuery.MAX_VALUE_LENGTH) @Pattern(regexp = NOT_BLANK) @Nullable String address,
    @RequestParam(required = false) @Size(min = 1, max = ListExchangesQuery.MAX_VALUE_LENGTH) @Pattern(regexp = NOT_BLANK) @Nullable String transactionHash,
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListExchangesQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListExchangesQuery.MAX_SIZE) int size) {
    var found = queryHandler.search(mapper.toQuery(exchangeId, status, address, transactionHash, page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
  }

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.EXCHANGE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExchangeResponse exchange(@PathVariable UUID exchangeId) {
    return mapper.toResponse(queryHandler.get(exchangeId));
  }

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.EXCHANGE_POSTINGS, produces = MediaType.APPLICATION_JSON_VALUE)
  PagedModel<OpsPostingResponse> postings(@PathVariable UUID exchangeId,
    @RequestParam(defaultValue = "0") @Min(0) @Max(ListPostingsQuery.MAX_PAGE) int page,
    @RequestParam(defaultValue = DEFAULT_SIZE) @Min(1) @Max(ListPostingsQuery.MAX_SIZE) int size) {
    var found = queryHandler.postingsOf(new ListPostingsQuery(exchangeId, page, size));
    var content = found.items().stream().map(mapper::toResponse).toList();
    return new PagedModel<>(new PageImpl<>(content, PageRequest.of(found.page(), found.size()), found.total()));
  }

  @Secured(Roles.OPERATOR)
  @GetMapping(path = OpsRoutes.EXCHANGE_COMPLIANCE_RECORD, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsComplianceRecordResponse complianceRecord(@PathVariable UUID exchangeId) {
    return mapper.toResponse(queryHandler.complianceRecordOf(exchangeId));
  }

  // An operator's Refund Address for a Guest who cannot give one (#42). The Idempotency-Key is 3 to 36 visible ASCII
  // characters: sent again with the same address and reason, it answers the Exchange as it is and changes nothing.
  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.EXCHANGE_REFUND_ADDRESS, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  OpsExchangeResponse setRefundAddress(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @OperatorIdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody SetRefundAddressRequest request) {
    var exchange = refundAddressService.set(exchangeId, mapper.toRefundAddressOrder(idempotencyKey, request),
      opsMapper.toUserDetails(operator));
    return mapper.toResponse(exchange);
  }

  // An operator emails a Guest a new action link (#43), to the address entered, once the deposit is checked to be the
  // Guest's. The answer says whether the email was sent; it never carries the token. Sent again with the same key,
  // address and reason, it answers the outcome on file and sends nothing, or sends again if none is on file.
  @Secured(Roles.OPERATOR)
  @PostMapping(path = OpsRoutes.EXCHANGE_ACTION_LINK, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ActionLinkReissueResponse reissueActionLink(@AuthenticationPrincipal Operator operator, @PathVariable UUID exchangeId,
    @OperatorIdempotencyKeyHeader String idempotencyKey, @Valid @RequestBody ReissueActionLinkRequest request) {
    var reissue = actionLinkReissueService.reissue(exchangeId, mapper.toActionLinkOrder(idempotencyKey, request),
      opsMapper.toUserDetails(operator));
    return mapper.toReissueResponse(exchangeId, reissue);
  }
}
