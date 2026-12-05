package com.cryptoswap.exchange.application.controller.guest.mapper;

import com.cryptoswap.exchange.api.model.ApprovalDecision;
import com.cryptoswap.exchange.api.model.ApprovalResponse;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.PayoutResponse;
import com.cryptoswap.exchange.api.model.RefundResponse;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Network;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.CreateExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VerifyingReason;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface GuestMapper {

  Asset toDomain(com.cryptoswap.exchange.api.model.Asset asset);

  Side toDomain(com.cryptoswap.exchange.api.model.Side side);

  com.cryptoswap.exchange.api.model.Asset toResponse(Asset asset);

  com.cryptoswap.exchange.api.model.Network toResponse(Network network);

  PairResponse toResponse(Pair pair);

  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  @Mapping(target = "minimum", source = "limits.minimum")
  @Mapping(target = "maximum", source = "limits.maximum")
  LimitsResponse toResponse(Pair pair, Limits limits);

  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  @Mapping(target = "sendAmount", source = "send")
  @Mapping(target = "receiveAmount", source = "receive")
  @Mapping(target = "minimum", source = "limits.minimum")
  @Mapping(target = "maximum", source = "limits.maximum")
  EstimateResponse toResponse(Estimate estimate);

  // An Asset's network and decimals are read through its own accessors, which are not bean getters.
  @Mapping(target = "asset", source = "asset")
  @Mapping(target = "network", expression = "java(toResponse(asset.network()))")
  @Mapping(target = "decimals", expression = "java(asset.decimals())")
  AssetResponse toAssetResponse(Asset asset);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  @Mapping(target = "exchangeId", source = "publicId")
  @Mapping(target = "status", expression = "java(toResponse(exchange.status()))")
  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  @Mapping(target = "delayed", expression = "java(exchange.isDelayed())")
  @Mapping(target = "verifyingReason", expression = "java(toResponse(exchange.verifyingReason()))")
  @Mapping(target = "payout", expression = "java(toPayoutResponse(exchange.payout()))")
  @Mapping(target = "failedReason", expression = "java(toResponse(exchange.refundReason()))")
  @Mapping(target = "refund", expression = "java(toRefundResponse(exchange))")
  @Mapping(target = "approval", expression = "java(toApprovalResponse(exchange))")
  ExchangeResponse toResponse(Exchange exchange);

  // The new Estimate an Exchange in Awaiting Approval asks the Guest to answer (#32), and the answer once the Guest gave
  // it; none outside Awaiting Approval. Time running out is no answer of the Guest's.
  default @Nullable ApprovalResponse toApprovalResponse(Exchange exchange) {
    var approval = exchange.approval();
    if (exchange.getCurrentState() != Exchange.Stage.AWAITING_APPROVAL || approval == null) {
      return null;
    }
    return new ApprovalResponse(toResponse(exchange.amountReceived()), toResponse(approval.freshReceive()),
      approval.deadline(), toResponse(approval.answer()));
  }

  default com.cryptoswap.exchange.api.model.@Nullable ApprovalAnswer toResponse(@Nullable ApprovalAnswer answer) {
    if (answer == null) {
      return null;
    }
    return switch (answer) {
      case APPROVED -> com.cryptoswap.exchange.api.model.ApprovalAnswer.APPROVED;
      case DECLINED -> com.cryptoswap.exchange.api.model.ApprovalAnswer.DECLINED;
      case TIMED_OUT -> null;
    };
  }

  // A Guest approves or declines; time running out is never sent.
  default ApprovalAnswer toDomain(ApprovalDecision decision) {
    return switch (decision) {
      case APPROVE -> ApprovalAnswer.APPROVED;
      case DECLINE -> ApprovalAnswer.DECLINED;
    };
  }

  // Where the refund of an Exchange that cannot complete stands (#30), none before a refund is due: no Refund Address
  // and nothing to refund send nothing; a refund transfer shows its amount once requested and its hash once confirmed.
  // An Exchange in Refund Pending asks for a Refund Address only while none is on file; once the Guest gave one, the
  // refund is under way with no amount yet (#31). The Refund Address is not shown.
  default @Nullable RefundResponse toRefundResponse(Exchange exchange) {
    if (exchange.refundReason() == null) {
      return null;
    }
    if (exchange.awaitsRefundAddress()) {
      return new RefundResponse(RefundState.NO_REFUND_ADDRESS, null, null);
    }
    var stage = exchange.getCurrentState();
    if (stage == Exchange.Stage.REFUND_UNAVAILABLE) {
      return new RefundResponse(RefundState.NOTHING_TO_REFUND, null, null);
    }
    var refund = exchange.refund();
    if (refund == null) {
      return new RefundResponse(RefundState.REFUNDING, null, null);
    }
    if (refund.state() == TransferState.COMPLETED) {
      return new RefundResponse(RefundState.REFUNDED, toResponse(refund.amount()), refund.transactionHash());
    }
    return new RefundResponse(RefundState.REFUNDING, toResponse(refund.amount()), null);
  }

  com.cryptoswap.exchange.api.model.@Nullable FailedReason toResponse(@Nullable RefundReason reason);

  // The payout once the Venue confirmed it (#28): its hash and the amount the Guest received. Before, none: the
  // amount requested is not what the Guest gets, and the Recipient Address is not shown.
  default @Nullable PayoutResponse toPayoutResponse(@Nullable PayoutTransfer payout) {
    if (payout == null || payout.state() != TransferState.COMPLETED) {
      return null;
    }
    return new PayoutResponse(Objects.requireNonNull(payout.transactionHash()),
      toResponse(Objects.requireNonNull(payout.paidOut())));
  }

  com.cryptoswap.exchange.api.model.@Nullable VerifyingReason toResponse(@Nullable VerifyingReason reason);

  ExchangeStatus toResponse(Exchange.Status status);

  // The vendor's transfer ID stays ours.
  DepositResponse toResponse(Deposit deposit);

  // The request as the domain takes it: a creation on the web channel (ADR-0006), its key the random
  // UUID IdempotencyKeyArgumentResolver read (ADR-0012), its amount checked against its Asset, and the
  // action secret replaced by its hash, so the secret goes no further than this method (ADR-0009).
  default CreateExchange toCommand(IdempotencyKey key, CreateExchangeRequest request) {
    var pair = new Pair(toDomain(request.send()), toDomain(request.receive()));
    return CreateExchange.builder()
      .channel(Channel.WEB)
      .idempotencyKey(key)
      .pair(pair)
      .entered(EnteredAmount.parse(request.amount(), toDomain(request.side()), pair))
      .recipientAddress(request.recipientAddress())
      .refundAddress(request.refundAddress())
      .email(request.email())
      .actionSecretHash(ActionSecretHash.of(request.actionSecret()))
      .build();
  }

  // MapStruct's own conversion uses toString(), which writes 6000 without trailing zeros as 6E+3.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }
}
