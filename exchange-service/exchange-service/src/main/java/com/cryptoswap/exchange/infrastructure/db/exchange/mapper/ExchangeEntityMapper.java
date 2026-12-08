package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummary;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.Approval;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositAddressCooldown;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMove;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrder;
import com.cryptoswap.exchange.infrastructure.db.exchange.ApprovalJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.CreationRequestEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositAddressCooldownJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.ExchangeSearchViewEntity;
import com.cryptoswap.exchange.infrastructure.db.exchange.HoldingMoveJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.PayoutJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundAddressOrderJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.StageHistoryEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.exchange.SweepJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.VenueOrderJson;
import com.github.f4b6a3.uuid.UuidCreator;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The Exchange's builder is package-private; MapStruct uses its canonical constructor. Amounts are
// stored as numbers, each with the Asset of its side; the stage column holds the current Stage, and
// reading back, the history alone gives it. A creation request's row id is made here: the domain has
// no use for it.
@Mapper(builder = @Builder(disableBuilder = true), imports = {BigDecimal.class, CryptoAmount.class, Objects.class,
  Pair.class,
  UuidCreator.class})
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
  ExchangeEntity toEntity(Exchange exchange);

  @Mapping(target = "pair", expression = "java(new Pair(Objects.requireNonNull(entity.getSendAsset()), "
    + "Objects.requireNonNull(entity.getReceiveAsset())))")
  @Mapping(target = "sendAmount", expression = "java(new CryptoAmount(Objects.requireNonNull(entity.getSendAmount()), "
    + "Objects.requireNonNull(entity.getSendAsset())))")
  @Mapping(target = "receiveAmount", expression = "java(new CryptoAmount("
    + "Objects.requireNonNull(entity.getReceiveAmount()), Objects.requireNonNull(entity.getReceiveAsset())))")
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

  // An Exchange has no sweep until it is requested.
  default @Nullable SweepJson toJson(@Nullable SweepTransfer sweep) {
    if (sweep == null) {
      return null;
    }
    var fee = sweep.networkFee();
    return new SweepJson(sweep.reference(), sweep.amount().toPlainString(), sweep.amount().asset(),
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
    return new SweepTransfer(json.reference(), new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      json.destinationAddress(), json.state(), json.transactionHash(), fee);
  }

  // An Exchange has no payout until it is requested.
  default @Nullable PayoutJson toJson(@Nullable PayoutTransfer payout) {
    if (payout == null) {
      return null;
    }
    return new PayoutJson(payout.reference(), payout.amount().toPlainString(), payout.amount().asset(),
      payout.recipientAddress(), payout.state(), payout.venueWithdrawalReference(), payout.transactionHash(),
      plainOf(payout.networkFee()), plainOf(payout.paidOut()), payout.failureReason());
  }

  default @Nullable PayoutTransfer toPayout(@Nullable PayoutJson json) {
    if (json == null) {
      return null;
    }
    return new PayoutTransfer(json.reference(), new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      json.recipientAddress(), json.state(), json.venueWithdrawalReference(), json.transactionHash(),
      amountOf(json.networkFee(), json.asset()), amountOf(json.paidOut(), json.asset()), json.failureReason());
  }

  // An Exchange has no refund until it is requested (#30).
  default @Nullable RefundJson toJson(@Nullable RefundTransfer refund) {
    if (refund == null) {
      return null;
    }
    var fee = refund.networkFee();
    return new RefundJson(refund.reference(), refund.amount().toPlainString(), refund.withheld().toPlainString(),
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
    return new RefundTransfer(json.reference(), new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.destinationAddress(), json.state(),
      json.transactionHash(), fee);
  }

  // An Exchange has no move to the holding wallet until it is requested (#34).
  default @Nullable HoldingMoveJson toJson(@Nullable HoldingMove move) {
    if (move == null) {
      return null;
    }
    var fee = move.networkFee();
    return new HoldingMoveJson(move.reference(), move.amount().toPlainString(), move.withheld().toPlainString(),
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
    return new HoldingMove(json.reference(), new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.state(), json.transactionHash(), fee);
  }

  // An Exchange waits on no approval until a fresh Estimate drifted (#32).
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

  // An Exchange has no cooldown until it is finished with its Deposit Address (#33).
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

  // An Exchange no operator gave a Refund Address keeps an empty list, stored as null (#42).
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

  default List<VenueOrderJson> toJson(List<VenueOrder> orders) {
    return orders.stream().map(ExchangeEntityMapper::toJson).toList();
  }

  // A row written before the first Venue Order has none.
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

  private static @Nullable String plainOf(@Nullable CryptoAmount amount) {
    return amount == null ? null : amount.toPlainString();
  }

  private static @Nullable CryptoAmount amountOf(@Nullable String value, Asset asset) {
    return value == null ? null : new CryptoAmount(new BigDecimal(value), asset);
  }

  // A creation's key is always there; the key of a Refund Address given in Refund Pending is null until one is (#31).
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
