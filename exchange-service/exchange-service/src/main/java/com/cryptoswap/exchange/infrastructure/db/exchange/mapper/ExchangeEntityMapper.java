package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.Approval;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositAddressCooldown;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositHistory;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositHoldingTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositReturn;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMove;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.OperatorRecovery;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.Review;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueReturnTransfer;
import com.cryptoswap.exchange.infrastructure.db.exchange.ApprovalJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.CooldownReviewActionJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.CreationRequestEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositAddressCooldownJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeSearchViewEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExtraDepositEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExtraDepositHistoryJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExtraDepositHoldingTransferJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExtraDepositOrderJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExtraDepositReturnJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.HeldRefundAddressOrderJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.HoldingMoveJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.OperatorRecoveryJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.PayoutJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundAddressOrderJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundScreeningJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ReviewJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.SeenDepositJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.StageHistoryEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.exchange.SweepJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.VenueOrderJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.VenueReturnJson;
import com.github.f4b6a3.uuid.UuidCreator;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(builder = @Builder(disableBuilder = true), imports = {BigDecimal.class, CryptoAmount.class, Objects.class,
  Pair.class,
  UuidCreator.class, List.class})
public interface ExchangeEntityMapper {

  @Mapping(target = "idempotencyKey", source = "idempotencyKey.value")
  @Mapping(target = "refundAddressKey", source = "refundAddressKey.value")
  @Mapping(target = "sendAsset", source = "pair.send")
  @Mapping(target = "receiveAsset", source = "pair.receive")
  @Mapping(target = "sendAmount", source = "sendAmount.value")
  @Mapping(target = "receiveAmount", source = "receiveAmount.value")
  @Mapping(target = "actionSecretHash", source = "actionSecretHash.value")
  @Mapping(target = "creationIpKey", source = "creationIpKey.value")
  @Mapping(target = "stage", expression = "java(exchange.getCurrentState())")
  @Mapping(target = "refusedPostings", expression = "java(exchange.refusedPostings().isEmpty() ? null : "
    + "exchange.refusedPostings())")
  @Mapping(target = "depositCandidates", expression = "java(toCandidateJson(exchange.depositCandidates()))")
  @Mapping(target = "openExtraDeposits", expression = "java(exchange.overlaidExtraDeposits())")
  @Mapping(target = "refundPendingExtraDeposits", expression = "java(exchange.refundPendingExtraDeposits())")
  @Mapping(target = "extraDeposits", expression = "java(toExtraDepositRows(exchange.extraDeposits()))")
  ExchangeEntity toEntity(Exchange exchange);

  @Mapping(target = "pair", expression = "java(new Pair(Objects.requireNonNull(entity.getSendAsset()), "
    + "Objects.requireNonNull(entity.getReceiveAsset())))")
  @Mapping(target = "sendAmount", expression = "java(new CryptoAmount(Objects.requireNonNull(entity.getSendAmount()), "
    + "Objects.requireNonNull(entity.getSendAsset())))")
  @Mapping(target = "receiveAmount", expression = "java(new CryptoAmount("
    + "Objects.requireNonNull(entity.getReceiveAmount()), Objects.requireNonNull(entity.getReceiveAsset())))")
  @Mapping(target = "refusedPostings", expression = "java(entity.getRefusedPostings() == null ? List.of() : "
    + "entity.getRefusedPostings())")
  @Mapping(target = "depositCandidates", expression = "java(toCandidates(entity.getDepositCandidates()))")
  @Mapping(target = "extraDeposits", expression = "java(toExtraDeposits(entity))")
  Exchange toDomain(ExchangeEntity entity);

  @Mapping(target = "exchangeId", source = "publicId")
  @Mapping(target = "sendAmount", expression = "java(new CryptoAmount(Objects.requireNonNull(row.getSendAmount()), "
    + "Objects.requireNonNull(row.getSendAsset())))")
  @Mapping(target = "receiveAmount", expression = "java(new CryptoAmount(Objects.requireNonNull(row.getReceiveAmount()), "
    + "Objects.requireNonNull(row.getReceiveAsset())))")
  @Mapping(target = "transactionHash", source = "depositTransactionHash")
  ExchangeSummary toSummary(ExchangeSearchViewEntity row);

  @Mapping(target = "id", expression = "java(UuidCreator.getTimeOrderedEpoch())")
  @Mapping(target = "idempotencyKey", source = "idempotencyKey.value")
  CreationRequestEntity toEntity(CreationRequest request);

  CreationRequest toDomain(CreationRequestEntity entity);

  StageHistoryEmbeddable toEmbeddable(StageHistory history);

  StageHistory toStageHistory(StageHistoryEmbeddable row);

  @Mapping(target = "amount", expression = "java(deposit.amount().toPlainString())")
  @Mapping(target = "asset", source = "amount.asset")
  DepositJson toJson(Deposit deposit);

  @Mapping(target = "withConfirmations", ignore = true)
  @Mapping(target = "amount", expression = "java(new CryptoAmount(new BigDecimal(json.amount()), json.asset()))")
  Deposit toDeposit(DepositJson json);

  default @Nullable SweepJson toJson(@Nullable SweepTransfer sweep) {
    if (sweep == null) {
      return null;
    }
    var fee = sweep.networkFee();
    return new SweepJson(sweep.reference(), sweep.attempt(), sweep.amount().toPlainString(), sweep.amount().asset(),
      sweep.destinationAddress(), sweep.state(), sweep.transactionHash(), fee == null ? null : fee.toPlainString(),
      fee == null ? null : fee.asset());
  }

  default @Nullable SweepTransfer toSweep(@Nullable SweepJson json) {
    if (json == null) {
      return null;
    }
    var feeValue = json.networkFee();
    var feeAsset = json.networkFeeAsset();
    var fee = feeValue == null || feeAsset == null ? null : new CryptoAmount(new BigDecimal(feeValue), feeAsset);
    return new SweepTransfer(json.reference(), attemptOf(json.attempt()),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      json.destinationAddress(), json.state(), json.transactionHash(), fee);
  }

  private static int attemptOf(@Nullable Integer attempt) {
    return attempt == null ? 1 : attempt;
  }

  default @Nullable PayoutJson toJson(@Nullable PayoutTransfer payout) {
    if (payout == null) {
      return null;
    }
    return new PayoutJson(payout.reference(), payout.attempt(), payout.amount().toPlainString(),
      payout.amount().asset(),
      payout.recipientAddress(), payout.state(), payout.venueWithdrawalReference(), payout.transactionHash(),
      plainOf(payout.networkFee()), plainOf(payout.paidOut()), payout.failureReason());
  }

  default @Nullable PayoutTransfer toPayout(@Nullable PayoutJson json) {
    if (json == null) {
      return null;
    }
    return new PayoutTransfer(json.reference(), attemptOf(json.attempt()),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      json.recipientAddress(), json.state(), json.venueWithdrawalReference(), json.transactionHash(),
      amountOf(json.networkFee(), json.asset()), amountOf(json.paidOut(), json.asset()), json.failureReason());
  }

  default @Nullable VenueReturnJson toJson(@Nullable VenueReturnTransfer venueReturn) {
    if (venueReturn == null) {
      return null;
    }
    return new VenueReturnJson(venueReturn.reference(), venueReturn.attempt(), venueReturn.amount().toPlainString(),
      venueReturn.amount().asset(), venueReturn.refundAddress(), venueReturn.state(),
      venueReturn.venueWithdrawalReference(), venueReturn.transactionHash(), plainOf(venueReturn.networkFee()),
      plainOf(venueReturn.amountReceived()), venueReturn.failureReason());
  }

  default @Nullable RefundScreeningJson toJson(@Nullable RefundScreening screening) {
    return refundScreeningJsonOf(screening);
  }

  private static @Nullable RefundScreeningJson refundScreeningJsonOf(@Nullable RefundScreening screening) {
    if (screening == null) {
      return null;
    }
    return new RefundScreeningJson(screening.number(), screening.reference(), screening.address(), screening.state(),
      screening.decision());
  }

  default @Nullable RefundScreening toRefundScreening(@Nullable RefundScreeningJson json) {
    return refundScreeningOf(json);
  }

  private static @Nullable RefundScreening refundScreeningOf(@Nullable RefundScreeningJson json) {
    if (json == null) {
      return null;
    }
    return new RefundScreening(json.number(), json.reference(), json.address(), json.state(), json.decision());
  }

  default @Nullable VenueReturnTransfer toVenueReturn(@Nullable VenueReturnJson json) {
    if (json == null) {
      return null;
    }
    return new VenueReturnTransfer(json.reference(), json.attempt(),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()), json.refundAddress(), json.state(),
      json.venueWithdrawalReference(), json.transactionHash(), amountOf(json.networkFee(), json.asset()),
      amountOf(json.amountReceived(), json.asset()), json.failureReason());
  }

  default @Nullable List<OperatorRecoveryJson> toRecoveryJson(List<OperatorRecovery> recoveries) {
    return recoveries.isEmpty()
      ? null
      : recoveries.stream()
        .map(order -> {
          var carriedOutAt = order.carriedOutAt();
          return new OperatorRecoveryJson(order.idempotencyKey(), order.action(), order.reason(), order.stage(),
            order.orderedAt().toString(), carriedOutAt == null ? null : carriedOutAt.toString());
        })
        .toList();
  }

  default List<OperatorRecovery> toRecoveries(@Nullable List<OperatorRecoveryJson> json) {
    return json == null
      ? List.of()
      : json.stream()
        .map(order -> {
          var carriedOutAt = order.carriedOutAt();
          return new OperatorRecovery(order.idempotencyKey(), order.action(), order.reason(), order.stage(),
            Instant.parse(order.orderedAt()), carriedOutAt == null ? null : Instant.parse(carriedOutAt));
        })
        .toList();
  }

  default @Nullable RefundJson toJson(@Nullable RefundTransfer refund) {
    if (refund == null) {
      return null;
    }
    var fee = refund.networkFee();
    return new RefundJson(refund.reference(), refund.attempt(), refund.amount().toPlainString(),
      refund.withheld().toPlainString(),
      refund.amount().asset(), refund.destinationAddress(), refund.state(), refund.transactionHash(),
      fee == null ? null : fee.toPlainString(), fee == null ? null : fee.asset());
  }

  default @Nullable RefundTransfer toRefund(@Nullable RefundJson json) {
    if (json == null) {
      return null;
    }
    var feeValue = json.networkFee();
    var feeAsset = json.networkFeeAsset();
    var fee = feeValue == null || feeAsset == null ? null : new CryptoAmount(new BigDecimal(feeValue), feeAsset);
    return new RefundTransfer(json.reference(), attemptOf(json.attempt()),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.destinationAddress(), json.state(),
      json.transactionHash(), fee);
  }

  default @Nullable HoldingMoveJson toJson(@Nullable HoldingMove move) {
    if (move == null) {
      return null;
    }
    var fee = move.networkFee();
    return new HoldingMoveJson(move.reference(), move.attempt(), move.amount().toPlainString(),
      move.withheld().toPlainString(),
      move.amount().asset(), move.state(), move.transactionHash(), fee == null ? null : fee.toPlainString(),
      fee == null ? null : fee.asset());
  }

  default @Nullable HoldingMove toHoldingMove(@Nullable HoldingMoveJson json) {
    if (json == null) {
      return null;
    }
    var feeValue = json.networkFee();
    var feeAsset = json.networkFeeAsset();
    var fee = feeValue == null || feeAsset == null ? null : new CryptoAmount(new BigDecimal(feeValue), feeAsset);
    return new HoldingMove(json.reference(), attemptOf(json.attempt()),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.state(), json.transactionHash(), fee);
  }

  default @Nullable ApprovalJson toJson(@Nullable Approval approval) {
    if (approval == null) {
      return null;
    }
    var key = approval.answerKey();
    var answeredAt = approval.answeredAt();
    return new ApprovalJson(approval.freshReceive().toPlainString(), approval.freshReceive().asset(),
      approval.deadline().toString(), approval.answer(), key == null ? null : key.value(),
      answeredAt == null ? null : answeredAt.toString());
  }

  default @Nullable Approval toApproval(@Nullable ApprovalJson json) {
    if (json == null) {
      return null;
    }
    var key = json.answerKey();
    var answeredAt = json.answeredAt();
    return new Approval(new CryptoAmount(new BigDecimal(json.freshReceive()), json.asset()),
      Instant.parse(json.deadline()), json.answer(), key == null ? null : new IdempotencyKey(key),
      answeredAt == null ? null : Instant.parse(answeredAt));
  }

  default @Nullable ReviewJson toJson(@Nullable Review review) {
    if (review == null) {
      return null;
    }
    return new ReviewJson(review.idempotencyKey(), review.outcome(), review.reason(), review.decidedAt().toString());
  }

  default @Nullable Review toReview(@Nullable ReviewJson json) {
    if (json == null) {
      return null;
    }
    return new Review(json.idempotencyKey(), json.outcome(), json.reason(), Instant.parse(json.decidedAt()));
  }

  default @Nullable DepositAddressCooldownJson toJson(@Nullable DepositAddressCooldown cooldown) {
    if (cooldown == null) {
      return null;
    }
    var releasedAt = cooldown.releasedAt();
    var heldAt = cooldown.heldAt();
    return new DepositAddressCooldownJson(cooldown.endsAt().toString(),
      releasedAt == null ? null : releasedAt.toString(), cooldown.heldBy(), heldAt == null ? null : heldAt.toString());
  }

  default @Nullable DepositAddressCooldown toDepositAddressCooldown(@Nullable DepositAddressCooldownJson json) {
    if (json == null) {
      return null;
    }
    var releasedAt = json.releasedAt();
    var heldAt = json.heldAt();
    return new DepositAddressCooldown(Instant.parse(json.endsAt()),
      releasedAt == null ? null : Instant.parse(releasedAt), json.heldBy(),
      heldAt == null ? null : Instant.parse(heldAt));
  }

  default @Nullable List<RefundAddressOrderJson> toRefundAddressOrderJson(List<RefundAddressOrder> orders) {
    return orders.isEmpty()
      ? null
      : orders.stream()
        .map(order -> new RefundAddressOrderJson(order.idempotencyKey(), order.refundAddress(), order.reason()))
        .toList();
  }

  default List<RefundAddressOrder> toRefundAddressOrders(@Nullable List<RefundAddressOrderJson> json) {
    return json == null
      ? List.of()
      : json.stream()
        .map(order -> new RefundAddressOrder(order.idempotencyKey(), order.refundAddress(), order.reason()))
        .toList();
  }

  default @Nullable List<HeldRefundAddressOrderJson> toHeldRefundAddressOrderJson(
    List<HeldRefundAddressOrder> orders) {
    return orders.isEmpty()
      ? null
      : orders.stream()
        .map(order -> new HeldRefundAddressOrderJson(order.idempotencyKey(), order.outcome().name(),
          order.refundAddress(), order.reason()))
        .toList();
  }

  default List<HeldRefundAddressOrder> toHeldRefundAddressOrders(@Nullable List<HeldRefundAddressOrderJson> json) {
    return json == null
      ? List.of()
      : json.stream()
        .map(order -> new HeldRefundAddressOrder(order.idempotencyKey(),
          HeldRefundAddressOutcome.valueOf(order.outcome()), order.refundAddress(), order.reason()))
        .toList();
  }

  default List<VenueOrderJson> toJson(List<VenueOrder> orders) {
    return orders.stream().map(ExchangeEntityMapper::toJson).toList();
  }

  default List<VenueOrder> toVenueOrders(@Nullable List<VenueOrderJson> json) {
    return json == null ? List.of() : json.stream().map(ExchangeEntityMapper::toVenueOrder).toList();
  }

  private static VenueOrderJson toJson(VenueOrder order) {
    return new VenueOrderJson(order.number(), order.reference(), order.amount().toPlainString(),
      order.amount().asset(), order.receiveAsset(), order.state(), order.venueOrderReference(),
      plainOf(order.sold()), plainOf(order.unfilled()), plainOf(order.tradableRemainder()), plainOf(order.proceeds()),
      plainOf(order.venueFee()), order.failureReason());
  }

  private static VenueOrder toVenueOrder(VenueOrderJson json) {
    return new VenueOrder(json.number(), json.reference(), new CryptoAmount(new BigDecimal(json.amount()),
      json.asset()), json.receiveAsset(), json.state(), json.venueOrderReference(), amountOf(json.sold(), json.asset()),
      amountOf(json.unfilled(), json.asset()), amountOf(json.tradableRemainder(), json.asset()),
      amountOf(json.proceeds(), json.receiveAsset()), amountOf(json.venueFee(), json.receiveAsset()),
      json.failureReason());
  }

  default @Nullable List<SeenDepositJson> toCandidateJson(List<SeenDeposit> candidates) {
    return candidates.isEmpty()
      ? null
      : candidates.stream()
        .map(seen -> new SeenDepositJson(seen.transferId(), seen.transactionHash(), seen.amount().toPlainString(),
          seen.amount().asset(), seen.confirmations()))
        .toList();
  }

  default List<SeenDeposit> toCandidates(@Nullable List<SeenDepositJson> json) {
    return json == null
      ? List.of()
      : json.stream()
        .map(seen -> new SeenDeposit(seen.transferId(), seen.transactionHash(),
          new CryptoAmount(new BigDecimal(seen.amount()), seen.asset()), seen.confirmations()))
        .toList();
  }

  default List<ExtraDepositEmbeddable> toExtraDepositRows(List<ExtraDeposit> deposits) {
    return new ArrayList<>(deposits.stream().map(ExchangeEntityMapper::toRow).toList());
  }

  default List<ExtraDeposit> toExtraDeposits(ExchangeEntity entity) {
    var exchangeId = Objects.requireNonNull(entity.getPublicId());
    var depositAddress = Objects.requireNonNull(entity.getDepositAddress());
    return entity.getExtraDeposits().stream().map(row -> toExtraDeposit(row, exchangeId, depositAddress)).toList();
  }

  private static ExtraDepositEmbeddable toRow(ExtraDeposit deposit) {
    var row = new ExtraDepositEmbeddable();
    row.setPublicId(deposit.publicId());
    row.setKind(deposit.kind());
    row.setTransferId(deposit.transferId());
    row.setTransactionHash(deposit.transactionHash());
    row.setAmount(deposit.amount().value());
    row.setAsset(deposit.amount().asset());
    row.setConfirmations(deposit.confirmations());
    row.setRequiredConfirmations(deposit.requiredConfirmations());
    row.setBelowMinimum(deposit.belowMinimum());
    row.setFirstSeenAt(deposit.firstSeenAt());
    row.setDroppedAt(deposit.droppedAt());
    row.setDelayed(deposit.delayed());
    row.setStatus(deposit.getCurrentState());
    row.setDepositReturn(toJson(deposit.depositReturn()));
    row.setOrders(deposit.orders().stream().map(ExchangeEntityMapper::toJson).toList());
    row.setStatusHistory(deposit.statusHistory().stream()
      .map(entry -> new ExtraDepositHistoryJson(entry.status(), entry.changedAt().toInstant().toString(),
        entry.changedBy().name(), entry.reason()))
      .toList());
    row.setHeldOn(deposit.heldOn());
    row.setAwaitingAddressSince(deposit.awaitingAddressSince());
    row.setHoldingMove(toJson(deposit.holdingMove()));
    row.setHoldingRefund(toJson(deposit.holdingRefund()));
    row.setRefundScreening(refundScreeningJsonOf(deposit.refundScreening()));
    row.setReviewActions(deposit.reviewActions().stream()
      .map(action -> new CooldownReviewActionJson(action.kind(), action.idempotencyKey(), action.reason(),
        action.operator(), action.screeningReference(), action.rescreened(),
        action.reportMadeAt() == null ? null : Objects.requireNonNull(action.reportMadeAt()).toString(),
        action.at().toString()))
      .toList());
    return row;
  }

  private static ExtraDeposit toExtraDeposit(ExtraDepositEmbeddable row, UUID exchangeId, String depositAddress) {
    var asset = Objects.requireNonNull(row.getAsset());
    return new ExtraDeposit(Objects.requireNonNull(row.getPublicId()), exchangeId, depositAddress,
      Objects.requireNonNull(row.getTransferId()), Objects.requireNonNull(row.getTransactionHash()),
      new CryptoAmount(Objects.requireNonNull(row.getAmount()), asset), row.getConfirmations(),
      row.getRequiredConfirmations(), row.isBelowMinimum(), Objects.requireNonNull(row.getFirstSeenAt()),
      row.getDroppedAt(), row.isDelayed(), toExtraDepositReturn(row.getDepositReturn()),
      Objects.requireNonNull(row.getOrders()).stream().map(ExchangeEntityMapper::toOrder).toList(),
      Objects.requireNonNull(row.getStatusHistory()).stream()
        .map(entry -> new ExtraDepositHistory(entry.status(), Instant.parse(entry.changedAt()).atZone(ZoneOffset.UTC),
          new UserDetails(entry.changedBy()), entry.reason()))
        .toList(),
      Objects.requireNonNull(row.getKind()),
      Objects.requireNonNullElse(row.getReviewActions(), List.<CooldownReviewActionJson>of()).stream()
        .map(json -> new CooldownReviewAction(json.kind(), json.idempotencyKey(), json.reason(), json.operator(),
          json.screeningReference(), json.rescreened(),
          json.reportMadeAt() == null ? null : Instant.parse(json.reportMadeAt()), Instant.parse(json.at())))
        .toList(),
      row.getHeldOn(), row.getAwaitingAddressSince(), toHoldingTransfer(row.getHoldingMove()),
      toHoldingTransfer(row.getHoldingRefund()), refundScreeningOf(row.getRefundScreening()));
  }

  private static @Nullable ExtraDepositHoldingTransferJson toJson(@Nullable ExtraDepositHoldingTransfer sent) {
    if (sent == null) {
      return null;
    }
    var fee = sent.networkFee();
    return new ExtraDepositHoldingTransferJson(sent.attempt(), sent.destinationAddress(),
      sent.amount().toPlainString(), sent.withheld().toPlainString(), sent.amount().asset(), sent.state(),
      sent.transactionHash(), fee == null ? null : fee.toPlainString(), fee == null ? null : fee.asset());
  }

  private static @Nullable ExtraDepositHoldingTransfer toHoldingTransfer(
    @Nullable ExtraDepositHoldingTransferJson json) {
    if (json == null) {
      return null;
    }
    var feeValue = json.networkFee();
    var feeAsset = json.networkFeeAsset();
    return new ExtraDepositHoldingTransfer(json.attempt(), json.destinationAddress(),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.state(), json.transactionHash(),
      feeValue == null || feeAsset == null ? null : new CryptoAmount(new BigDecimal(feeValue), feeAsset));
  }

  private static @Nullable ExtraDepositReturnJson toJson(@Nullable ExtraDepositReturn sent) {
    if (sent == null) {
      return null;
    }
    var fee = sent.networkFee();
    return new ExtraDepositReturnJson(sent.attempt(), sent.idempotencyKey(), sent.destinationAddress(),
      sent.amount().toPlainString(), sent.withheld().toPlainString(), sent.amount().asset(), sent.state(),
      sent.transactionHash(), fee == null ? null : fee.toPlainString(), fee == null ? null : fee.asset());
  }

  private static @Nullable ExtraDepositReturn toExtraDepositReturn(@Nullable ExtraDepositReturnJson json) {
    if (json == null) {
      return null;
    }
    var feeValue = json.networkFee();
    var feeAsset = json.networkFeeAsset();
    return new ExtraDepositReturn(json.attempt(), json.idempotencyKey(), json.destinationAddress(),
      new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.state(), json.transactionHash(),
      feeValue == null || feeAsset == null ? null : new CryptoAmount(new BigDecimal(feeValue), feeAsset));
  }

  private static ExtraDepositOrderJson toJson(ExtraDepositOrder order) {
    var fee = order.feeEstimate();
    return new ExtraDepositOrderJson(order.kind(), order.idempotencyKey(), order.destinationAddress(), order.reason(),
      order.operator(), fee == null ? null : fee.toPlainString(), fee == null ? null : fee.asset(),
      order.orderedAt().toString(), order.carriedOut());
  }

  private static ExtraDepositOrder toOrder(ExtraDepositOrderJson json) {
    var feeValue = json.feeEstimate();
    var feeAsset = json.feeEstimateAsset();
    return new ExtraDepositOrder(json.kind(), json.idempotencyKey(), json.destinationAddress(), json.reason(),
      json.operator(), feeValue == null || feeAsset == null
        ? null
        : new CryptoAmount(new BigDecimal(feeValue),
          feeAsset),
      Instant.parse(json.orderedAt()), json.carriedOut());
  }

  private static @Nullable String plainOf(@Nullable CryptoAmount amount) {
    return amount == null ? null : amount.toPlainString();
  }

  private static @Nullable CryptoAmount amountOf(@Nullable String value, Asset asset) {
    return value == null ? null : new CryptoAmount(new BigDecimal(value), asset);
  }

  default @Nullable IdempotencyKey toIdempotencyKey(@Nullable UUID value) {
    return value == null ? null : new IdempotencyKey(value);
  }

  default ActionSecretHash toActionSecretHash(String value) {
    return new ActionSecretHash(value);
  }

  default @Nullable IpKey toIpKey(@Nullable String value) {
    return value == null ? null : new IpKey(value);
  }

  default Instant toInstant(ZonedDateTime changedAt) {
    return changedAt.toInstant();
  }

  default ZonedDateTime toUtc(Instant changedAt) {
    return changedAt.atZone(ZoneOffset.UTC);
  }

  default String toName(UserDetails changedBy) {
    return changedBy.name();
  }

  default UserDetails toUserDetails(String name) {
    return new UserDetails(name);
  }
}
