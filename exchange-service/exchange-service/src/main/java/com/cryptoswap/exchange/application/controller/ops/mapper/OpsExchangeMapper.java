package com.cryptoswap.exchange.application.controller.ops.mapper;

import com.cryptoswap.exchange.api.model.ActionLinkOutcome;
import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.domain.exchange.model.ledger.Posting;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// Between the Ops Console's Exchange routes (#36) and the domain. Every response is an allow-list of fields: none
// has a field for the action secret or its hash (ADR-0009), the email or the idempotency key. A Stage missing from
// ExchangeStage fails the build here.
@Mapper
public interface OpsExchangeMapper {

  Exchange.Status toDomain(ExchangeStatus status);

  default ListExchangesQuery toQuery(@Nullable UUID exchangeId, @Nullable ExchangeStatus status,
    @Nullable String address, @Nullable String transactionHash, int page, int size) {
    return new ListExchangesQuery(exchangeId, status == null ? null : toDomain(status), address, transactionHash,
      page, size);
  }

  @Mapping(target = "status", expression = "java(toResponse(summary.status()))")
  OpsExchangeSummaryResponse toResponse(ExchangeSummary summary);

  @Mapping(target = "exchangeId", source = "publicId")
  @Mapping(target = "status", expression = "java(toResponse(exchange.status()))")
  @Mapping(target = "stage", expression = "java(toResponse(exchange.getCurrentState()))")
  @Mapping(target = "delayed", expression = "java(exchange.isDelayed())")
  OpsExchangeResponse toResponse(Exchange exchange);

  OpsDepositResponse toResponse(Deposit deposit);

  StageHistoryResponse toResponse(StageHistory history);

  ExchangeStatus toResponse(Exchange.Status status);

  ExchangeStage toResponse(Exchange.Stage stage);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  OpsPostingResponse toResponse(Posting posting);

  OpsPostingEntryResponse toResponse(PostingEntry entry);

  OpsComplianceRecordResponse toResponse(ComplianceRecord record);

  OpsComplianceRecordResponse.RecipientAddressScreening toResponse(
    ComplianceRecord.RecipientAddressScreening screening);

  OpsComplianceRecordResponse.DepositScreening toResponse(ComplianceRecord.DepositScreening screening);

  OpsComplianceRecordResponse.ReviewDecision toResponse(ComplianceRecord.ReviewDecision decision);

  OpsComplianceRecordResponse.KycDocument toResponse(ComplianceRecord.KycDocument document);

  default Instant toInstant(ZonedDateTime changedAt) {
    return changedAt.toInstant();
  }

  default String toName(UserDetails changedBy) {
    return changedBy.name();
  }

  // MapStruct's own conversion uses toString(), which writes 6000 without trailing zeros as 6E+3.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }

  default RefundAddressOrder toRefundAddressOrder(String key, SetRefundAddressRequest request) {
    return new RefundAddressOrder(key, request.refundAddress(), request.reason());
  }

  default ActionLinkOrder toActionLinkOrder(String key, ReissueActionLinkRequest request) {
    return new ActionLinkOrder(key, request.email(), request.reason());
  }

  // The reissue holds the Exchange's internal id, so the answer takes the Exchange ID the operator asked about.
  default ActionLinkReissueResponse toReissueResponse(UUID exchangeId, ActionLinkReissue reissue) {
    return new ActionLinkReissueResponse(exchangeId,
      ActionLinkOutcome.valueOf(Objects.requireNonNull(reissue.outcome(), "outcome").name()));
  }
}
