package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ScreeningResult;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;

@NoArgsConstructor(access = PRIVATE)
public final class ExtraDepositFixtures {

  public static final String EXTRA_TRANSFER_ID = "c3d4e5f6a7b8490a8b1c2d3e4f5a6b7c";
  public static final String EXTRA_TRANSACTION_HASH = "1a3c5e7f9b2d4f6a8c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f1a3c5e7f9b2d4f";

  public static SeenDeposit wrongAssetSeen(int confirmations) {
    return new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, cryptoAmount("1.25", Asset.ETH), confirmations);
  }

  public static SeenDeposit sameAssetSeen(int confirmations) {
    return new SeenDeposit(EXTRA_TRANSFER_ID, EXTRA_TRANSACTION_HASH, cryptoAmount("0.3", Asset.BTC), confirmations);
  }

  public static ExtraDeposit firstSeenBy(Exchange exchange, SeenDeposit seen) {
    return ExtraDeposit.firstSeen(exchange.publicId(), exchange.depositAddress(), seen, ExtraDeposit.Kind.IRREGULAR,
      REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK);
  }

  public static Exchange withPostedExtraDeposit(Exchange exchange) {
    return withPostedExtraDeposit(exchange, wrongAssetSeen(12));
  }

  public static Exchange withPostedExtraDeposit(Exchange exchange, SeenDeposit seen) {
    var transferId = seen.transferId();
    var updater = new ExchangeStateUpdater();
    var opened = updater.apply(exchange, exchange.depositSteps(seen, REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
    var triggered = updater
      .apply(opened,
        opened.extraDepositDueSteps(transferId, SOME_ADDRESS_COOLDOWN,
          SOME_DEPOSIT_CLOCK))
      .getLast()
      .exchange();
    var reference = triggered.requireExtraDeposit(transferId).awaitedReference().orElseThrow();
    return updater.apply(triggered, triggered.extraDepositPostedSteps(transferId, reference,
      PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK)).getLast().exchange();
  }

  public static Exchange withFeeRefusedExtraDeposit(Exchange exchange) {
    var updater = new ExchangeStateUpdater();
    var posted = withPostedExtraDeposit(exchange);
    var depositId = posted.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = posted.orderExtraDeposit(depositId, new ExtraDepositOrder(ExtraDepositOrderKind.RETURN,
      "fee-refused-first-return", SOME_REFUND_ADDRESS, "Guest asked", "alice", cryptoAmount("0.002", Asset.ETH),
      SOME_DEPOSIT_CLOCK.instant(), false), SOME_DEPOSIT_CLOCK).exchange();
    var triggered = updater
      .apply(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK))
      .getLast().exchange();
    var send = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    var failed = updater.apply(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, send,
      new TransferResult(TransferOutcome.FAILED, null, cryptoAmount("0.0007", Asset.ETH)), SOME_DEPOSIT_CLOCK))
      .getLast().exchange();
    var fee = failed.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return updater.apply(failed, failed.extraDepositPostedSteps(EXTRA_TRANSFER_ID, fee, PostingOutcome.REFUSED,
      SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK)).getLast().exchange();
  }

  public static Exchange withClosedAndDroppedExtraDeposit(Exchange exchange) {
    var updater = new ExchangeStateUpdater();
    var posted = withPostedExtraDeposit(exchange);
    var depositId = posted.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = posted.orderExtraDeposit(depositId, new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE,
      "closed-by-hand", null, "Returned by hand", "alice", null, SOME_DEPOSIT_CLOCK.instant(), false),
      SOME_DEPOSIT_CLOCK).exchange();
    var closed = updater
      .apply(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK))
      .getLast().exchange();
    return updater.apply(closed, closed.dropExtraDepositSteps(EXTRA_TRANSFER_ID, SOME_DEPOSIT_CLOCK)).getLast()
      .exchange();
  }

  public static Exchange withClosedAndDroppedExtraDepositRefused(Exchange exchange) {
    var dropped = withClosedAndDroppedExtraDeposit(exchange);
    var reference = dropped.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return new ExchangeStateUpdater().apply(dropped, dropped.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference,
      PostingOutcome.REFUSED, SOME_ADDRESS_COOLDOWN, SOME_DEPOSIT_CLOCK)).getLast().exchange();
  }

  public static final String CLOSE_WHILE_CONFIRMING_KEY = "close-while-confirming";

  public static ExtraDepositOrder closeWhileConfirmingOrder() {
    return new ExtraDepositOrder(ExtraDepositOrderKind.CLOSE, CLOSE_WHILE_CONFIRMING_KEY, null, "Never confirmed",
      "alice", null, SOME_COOLDOWN_END_CLOCK.instant(), false);
  }

  public static Exchange withClosedConfirmingExtraDeposit(Exchange cooling) {
    var updater = new ExchangeStateUpdater();
    var opened = updater.apply(cooling, cooling.depositSteps(wrongAssetSeen(0), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
    var depositId = opened.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    var ordered = opened.orderExtraDeposit(depositId, closeWhileConfirmingOrder(), SOME_COOLDOWN_END_CLOCK)
      .exchange();
    return updater
      .apply(ordered, ordered.extraDepositDueSteps(EXTRA_TRANSFER_ID, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK))
      .getLast().exchange();
  }

  public static Exchange withReopenedExtraDeposit(Exchange cooling) {
    var closed = withClosedConfirmingExtraDeposit(cooling);
    return new ExchangeStateUpdater().apply(closed, closed.depositSteps(wrongAssetSeen(12), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_END_CLOCK)).getLast().exchange();
  }

  public static Exchange withReopenedExtraDepositPosted(Exchange cooling, PostingOutcome outcome) {
    var reopened = withReopenedExtraDeposit(cooling);
    var reference = reopened.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return new ExchangeStateUpdater().apply(reopened, reopened.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference,
      outcome, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_END_CLOCK)).getLast().exchange();
  }

  public static Exchange withConfirmingExtraDeposit(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.depositSteps(wrongAssetSeen(0), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
  }

  public static final CryptoAmount SOME_COOLDOWN_REFUND_FEE = cryptoAmount("0.0001", Asset.BTC);

  public static Exchange withScreeningCooldownDeposit(Exchange cooling) {
    var updater = new ExchangeStateUpdater();
    var opened = updater.apply(cooling, cooling.depositSteps(sameAssetSeen(12), REQUIRED_CONFIRMATIONS,
      EXTRA_DEPOSIT_MINIMUMS, SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
    var triggered = due(opened);
    var reference = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    var posted = updater.apply(triggered, triggered.extraDepositPostedSteps(EXTRA_TRANSFER_ID, reference,
      PostingOutcome.POSTED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
    return due(posted);
  }

  public static String cooldownScreeningReference(Exchange exchange) {
    return exchange.publicId() + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":SCREENING:1";
  }

  public static Exchange withScreenedCooldownDeposit(Exchange cooling) {
    var screening = withScreeningCooldownDeposit(cooling);
    return new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID,
      cooldownScreeningReference(screening), ScreeningDecision.PROCEED, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN,
      SOME_COOLDOWN_START_CLOCK)).getLast()
      .exchange();
  }

  public static final Clock SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK = Clock.offset(SOME_COOLDOWN_START_CLOCK,
    Duration.ofDays(7));
  public static final String SOME_HOLDING_MOVE_HASH = "4c6e8a0b2d4f6a8c0e2b4d6f8a0c2e4b6d8f0a2c4e6b8d0f1a3c5e7f9b1d3f5a";

  public static Exchange withWaitingCooldownDeposit(Exchange coolingWithoutRefundAddress) {
    return due(withScreenedCooldownDeposit(coolingWithoutRefundAddress));
  }

  public static Exchange withMoveFailedCooldownDeposit(Exchange coolingWithoutRefundAddress) {
    var waiting = withWaitingCooldownDeposit(coolingWithoutRefundAddress);
    return new ExchangeStateUpdater().apply(waiting, waiting.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID,
      RefundFeeQuote.REFUSED, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast().exchange();
  }

  public static Exchange withMovedCooldownDeposit(Exchange cooling) {
    var updater = new ExchangeStateUpdater();
    var waiting = withWaitingCooldownDeposit(cooling);
    var triggered = updater.apply(waiting, waiting.extraDepositHoldingMoveSteps(EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE), SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast()
      .exchange();
    var move = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    var sent = updater.apply(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, move,
      new TransferResult(TransferOutcome.COMPLETED, SOME_HOLDING_MOVE_HASH, null), SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK))
      .getLast().exchange();
    var posting = sent.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return updater.apply(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, posting, PostingOutcome.POSTED,
      SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK)).getLast().exchange();
  }

  public static Exchange withAddressForMovedCooldownDeposit(Exchange coolingWithoutRefundAddress) {
    return withMovedCooldownDeposit(coolingWithoutRefundAddress).setRefundAddress(SOME_REFUND_ADDRESS_ORDER)
      .exchange();
  }

  public static Exchange withHeldCooldownDeposit(Exchange cooling, ScreeningDecision decision) {
    var screening = withScreeningCooldownDeposit(cooling);
    return new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID,
      cooldownScreeningReference(screening), decision, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN,
      SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
  }

  public static CooldownReviewAction cooldownReview(CooldownReviewAction.Kind kind, String idempotencyKey,
    String screeningReference, boolean rescreened, Clock clock) {
    return new CooldownReviewAction(kind, idempotencyKey, SOME_COOLDOWN_REVIEW_REASON, "ops-alice",
      screeningReference, rescreened, null, clock.instant().truncatedTo(ChronoUnit.MICROS));
  }

  public static final String SOME_COOLDOWN_REVIEW_REASON = "Checked by compliance";

  public static Exchange heldCooldownExchange() {
    return withHeldCooldownDeposit(CooldownFixtures.finishedCoolingExchange(), ScreeningDecision.HOLD);
  }

  public static ComplianceRecord heldCooldownComplianceRecord(Exchange held, ScreeningResult result, Clock clock) {
    var deposit = held.requireExtraDeposit(EXTRA_TRANSFER_ID);
    return new ComplianceRecord(held.publicId(), List.of(),
      List.of(new ComplianceRecord.DepositScreening(cooldownScreeningReference(held), held.depositAddress(),
        deposit.transactionHash(), deposit.amount(), result, ScreeningDecision.HOLD, clock.instant())),
      List.of(), List.of());
  }

  public static Exchange withRefundedCooldownDeposit(Exchange cooling, Clock clock) {
    var updater = new ExchangeStateUpdater();
    var triggered = refundScreened(withRefundScreeningCooldownDeposit(cooling), ScreeningDecision.PROCEED,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE));
    var sending = triggered.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    var sent = updater.apply(triggered, triggered.extraDepositTransferSteps(EXTRA_TRANSFER_ID, sending,
      new TransferResult(TransferOutcome.COMPLETED, EXTRA_TRANSACTION_HASH, null), clock)).getLast().exchange();
    var posting = sent.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return updater.apply(sent, sent.extraDepositPostedSteps(EXTRA_TRANSFER_ID, posting, PostingOutcome.POSTED,
      SOME_ADDRESS_COOLDOWN, clock)).getLast().exchange();
  }

  public static String cooldownRefundScreeningReference(Exchange exchange, int number) {
    return exchange.publicId() + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":ADDRESS:"
      + number;
  }

  public static Exchange withRefundScreeningCooldownDeposit(Exchange cooling) {
    return due(withScreenedCooldownDeposit(cooling));
  }

  public static Exchange withRefundScreeningMovedCooldownDeposit(Exchange coolingWithoutRefundAddress) {
    return due(withAddressForMovedCooldownDeposit(coolingWithoutRefundAddress));
  }

  public static Exchange refundScreened(Exchange screening, ScreeningDecision decision, RefundFeeQuote fee) {
    var reference = screening.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
    return new ExchangeStateUpdater().apply(screening, screening.extraDepositScreenedSteps(EXTRA_TRANSFER_ID,
      reference, decision, fee, SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
  }

  private static Exchange due(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.extraDepositDueSteps(EXTRA_TRANSFER_ID,
      SOME_ADDRESS_COOLDOWN, SOME_COOLDOWN_START_CLOCK)).getLast().exchange();
  }
}
