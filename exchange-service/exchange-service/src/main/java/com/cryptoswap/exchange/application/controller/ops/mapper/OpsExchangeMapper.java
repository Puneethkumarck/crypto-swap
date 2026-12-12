package com.cryptoswap.exchange.application.controller.ops.mapper;

import com.cryptoswap.exchange.api.model.ActionLinkOutcome;
import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.CooldownReviewOutcome;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositKind;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkResponse;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsCooldownReviewActionResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositHoldingTransferResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderKind;
import com.cryptoswap.exchange.api.model.OpsExtraDepositOrderResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositReturnResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsTransferResponse;
import com.cryptoswap.exchange.api.model.OpsTransferState;
import com.cryptoswap.exchange.api.model.OpsVenueOrderResponse;
import com.cryptoswap.exchange.api.model.RecoveryOrderRequest;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExchangeTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositHoldingTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositReturn;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrder;
import com.cryptoswap.exchange.domain.exchange.model.ledger.Posting;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkOrder;
import com.cryptoswap.exchange.domain.notice.model.core.ActionLinkReissue;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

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
  @Mapping(target = "transfers", expression = "java(toTransferResponses(exchange.transfers()))")
  @Mapping(target = "ownStatus", expression = "java(toResponse(exchange.ownStatus()))")
  OpsExchangeResponse toResponse(Exchange exchange);

  @Mapping(target = "extraDepositId", source = "publicId")
  @Mapping(target = "status", expression = "java(toResponse(deposit.getCurrentState()))")
  @Mapping(target = "returnable", expression = "java(deposit.isReturnable())")
  @Mapping(target = "retryOffered", expression = "java(deposit.offersRetry())")
  @Mapping(target = "open", expression = "java(deposit.countsAsOpen())")
  @Mapping(target = "closed", expression = "java(deposit.wasClosed())")
  @Mapping(target = "pendingOrder", expression = "java(deposit.pendingOrder().map(this::toResponse).orElse(null))")
  @Mapping(target = "underReview", expression = "java(deposit.underReview())")
  @Mapping(target = "reportDue", expression = "java(deposit.reportDue())")
  @Mapping(target = "reportMadeAt", expression = "java(deposit.reportMadeAt().orElse(null))")
  @Mapping(target = "refundPending", expression = "java(deposit.refundPending())")
  @Mapping(target = "holdingMove", expression = "java(toHoldingResponse(deposit, deposit.holdingMove(), "
    + "ExtraDeposit.Step.HOLD))")
  @Mapping(target = "holdingRefund", expression = "java(toHoldingResponse(deposit, deposit.holdingRefund(), "
    + "ExtraDeposit.Step.CLAIM))")
  OpsExtraDepositResponse toResponse(ExtraDeposit deposit);

  default @Nullable OpsExtraDepositHoldingTransferResponse toHoldingResponse(ExtraDeposit deposit,
    @Nullable ExtraDepositHoldingTransfer transfer, ExtraDeposit.Step step) {
    if (transfer == null) {
      return null;
    }
    var fee = transfer.networkFee();
    return new OpsExtraDepositHoldingTransferResponse(transfer.attempt(), deposit.referenceOf(step,
      transfer.attempt()), transfer.destinationAddress(), toResponse(transfer.amount()),
      toResponse(transfer.withheld()), toResponse(transfer.state()), transfer.transactionHash(),
      fee == null ? null : toResponse(fee));
  }

  OpsCooldownReviewActionResponse toResponse(CooldownReviewAction action);

  CooldownReviewAction.Kind toDomain(CooldownReviewOutcome outcome);

  OpsExtraDepositOrderResponse toResponse(ExtraDepositOrder order);

  OpsExtraDepositOrderKind toResponse(ExtraDepositOrderKind kind);

  ExtraDepositStatus toResponse(ExtraDeposit.Status status);

  ExtraDepositKind toResponse(ExtraDeposit.Kind kind);

  @Mapping(target = "attempt", source = "attempt")
  OpsExtraDepositReturnResponse toResponse(ExtraDepositReturn depositReturn);

  OpsVenueOrderResponse toResponse(VenueOrder order);

  List<OpsTransferResponse> toTransferResponses(List<ExchangeTransfer> transfers);

  OpsTransferResponse toResponse(ExchangeTransfer transfer);

  OpsDepositResponse toResponse(Deposit deposit);

  StageHistoryResponse toResponse(StageHistory history);

  ExchangeStatus toResponse(Exchange.Status status);

  ExchangeStage toResponse(Exchange.Stage stage);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  OpsTransferState toResponse(TransferState state);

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

  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }

  default RefundAddressOrder toRefundAddressOrder(String key, SetRefundAddressRequest request) {
    return new RefundAddressOrder(key, request.refundAddress(), request.reason());
  }

  default RecoveryOrder toRecoveryOrder(String key, RecoveryOrderRequest request) {
    return new RecoveryOrder(key, toDomain(request.action()), request.reason());
  }

  com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction toDomain(
    com.cryptoswap.exchange.api.model.RecoveryAction action);

  default HeldRefundAddressOrder toHeldRefundAddressOrder(String key, HeldRefundAddressDecisionRequest request) {
    return new HeldRefundAddressOrder(key, toDomain(request.outcome()), request.refundAddress(), request.reason());
  }

  com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome toDomain(
    com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome outcome);

  default ReviewOrder toReviewOrder(String key, ReviewDecisionRequest request) {
    return new ReviewOrder(key, toDomain(request.outcome()), request.reason());
  }

  com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome toDomain(
    com.cryptoswap.exchange.api.model.ReviewOutcome outcome);

  KycDocumentLinkResponse toResponse(KycDocumentLink link);

  default KycDocumentOrder toKycDocumentOrder(String key, KycDocumentLinkRequest request) {
    return new KycDocumentOrder(key, request.documentReference(), request.reason());
  }

  default ActionLinkOrder toActionLinkOrder(String key, ReissueActionLinkRequest request) {
    return new ActionLinkOrder(key, request.email(), request.reason());
  }

  default ActionLinkReissueResponse toReissueResponse(UUID exchangeId, ActionLinkReissue reissue) {
    return new ActionLinkReissueResponse(exchangeId,
      ActionLinkOutcome.valueOf(Objects.requireNonNull(reissue.outcome(), "outcome").name()));
  }
}
