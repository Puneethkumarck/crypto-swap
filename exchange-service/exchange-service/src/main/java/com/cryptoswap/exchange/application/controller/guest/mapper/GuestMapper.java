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
import com.cryptoswap.exchange.api.model.LaterDepositRefundState;
import com.cryptoswap.exchange.api.model.LaterDepositResponse;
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
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDepositState;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VerifyingReason;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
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
  @Mapping(target = "ownStatus", expression = "java(ownStatusOf(exchange))")
  @Mapping(target = "payout", expression = "java(toPayoutResponse(exchange.payout()))")
  @Mapping(target = "failedReason", expression = "java(toResponse(exchange.refundReason()))")
  @Mapping(target = "refund", expression = "java(toRefundResponse(exchange))")
  @Mapping(target = "approval", expression = "java(toApprovalResponse(exchange))")
  @Mapping(target = "laterDeposits", expression = "java(toLaterDeposits(exchange))")
  ExchangeResponse toResponse(Exchange exchange);

  default @Nullable List<LaterDepositResponse> toLaterDeposits(Exchange exchange) {
    var onFile = exchange.refundAddress() != null;
    var held = exchange.heldRefundAddress() != null;
    var listed = exchange.extraDeposits().stream()
      .sorted(Comparator.comparing(ExtraDeposit::firstSeenAt))
      .flatMap(deposit -> deposit.laterDepositState(onFile, held).stream()
        .map(state -> toLaterDeposit(deposit, state)))
      .toList();
    return listed.isEmpty() ? null : listed;
  }

  default LaterDepositResponse toLaterDeposit(ExtraDeposit deposit, LaterDepositState state) {
    var sent = state == LaterDepositState.REFUNDED ? deposit.refundSent().orElse(null) : null;
    return new LaterDepositResponse(toResponse(deposit.amount()), deposit.firstSeenAt(),
      LaterDepositRefundState.valueOf(state.name()), state == LaterDepositState.REFUNDING && deposit.refundStopped(),
      sent == null ? null : toResponse(sent.amount()),
      sent == null ? null : sent.transactionHash());
  }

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

  default ApprovalAnswer toDomain(ApprovalDecision decision) {
    return switch (decision) {
      case APPROVE -> ApprovalAnswer.APPROVED;
      case DECLINE -> ApprovalAnswer.DECLINED;
    };
  }

  default @Nullable RefundResponse toRefundResponse(Exchange exchange) {
    if (exchange.refundReason() == null) {
      return null;
    }
    if (exchange.ownStageHoldsRefundAddress()) {
      return new RefundResponse(RefundState.ADDRESS_HELD, null, null);
    }
    if (exchange.ownStageAwaitsRefundAddress()) {
      return new RefundResponse(RefundState.NO_REFUND_ADDRESS, null, null);
    }
    var venueReturn = exchange.venueReturn();
    if (venueReturn != null) {
      return venueReturn.state() == TransferState.COMPLETED
        ? new RefundResponse(RefundState.REFUNDED, toResponse(Objects.requireNonNull(venueReturn.amountReceived())),
          venueReturn.transactionHash())
        : new RefundResponse(RefundState.REFUNDING, toResponse(venueReturn.amount()), null);
    }
    if (exchange.returnsConvertedDeposit()) {
      return new RefundResponse(RefundState.REFUNDING, toResponse(exchange.venueReturnAmount()), null);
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

  default @Nullable PayoutResponse toPayoutResponse(@Nullable PayoutTransfer payout) {
    if (payout == null || payout.state() != TransferState.COMPLETED) {
      return null;
    }
    return new PayoutResponse(Objects.requireNonNull(payout.transactionHash()),
      toResponse(Objects.requireNonNull(payout.paidOut())));
  }

  com.cryptoswap.exchange.api.model.@Nullable VerifyingReason toResponse(@Nullable VerifyingReason reason);

  ExchangeStatus toResponse(Exchange.Status status);

  DepositResponse toResponse(Deposit deposit);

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

  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }

  default @Nullable ExchangeStatus ownStatusOf(Exchange exchange) {
    return exchange.status() == exchange.ownStatus() ? null : toResponse(exchange.ownStatus());
  }
}
