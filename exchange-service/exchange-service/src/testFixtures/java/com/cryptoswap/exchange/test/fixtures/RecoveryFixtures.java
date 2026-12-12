package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.uniquePostingExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueScreenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.uniqueSweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class RecoveryFixtures {

  public static final String SOME_RECOVERY_KEY = "recovery-1";
  public static final String SOME_RECOVERY_REASON = "Ledger fixed, posting again";
  public static final String SOME_HELD_REFUND_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  public static final RecoveryOrder SOME_RETRY_ORDER = new RecoveryOrder(SOME_RECOVERY_KEY, RecoveryAction.RETRY,
    SOME_RECOVERY_REASON);
  public static final RecoveryOrder SOME_REFUND_ORDER = new RecoveryOrder(SOME_RECOVERY_KEY, RecoveryAction.REFUND,
    SOME_RECOVERY_REASON);
  public static final RecoveryOrder SOME_RETURN_ORDER = new RecoveryOrder(SOME_RECOVERY_KEY, RecoveryAction.RETURN,
    SOME_RECOVERY_REASON);

  public static final CryptoAmount SOME_RETURN_FEE = new CryptoAmount(new BigDecimal("0.00002"), Asset.BTC);
  public static final CryptoAmount SOME_RETURN_LEFTOVER = new CryptoAmount(BigDecimal.ZERO, Asset.BTC);
  public static final CryptoAmount SOME_RETURNED = new CryptoAmount(new BigDecimal("0.49998"), Asset.BTC);
  public static final String SOME_RETURN_HASH = "9c8f1bd4a1e3c5e3f0a3c7c1a7b5f1e2d3c4b5a6978877665544332211009988";
  public static final String SOME_RETURN_FAILURE = "Binance refused the withdrawal with 400 and code -4026";
  public static final PayoutResult COMPLETED_RETURN = PayoutResult.completed(SOME_SWEPT_AMOUNT,
    SOME_BINANCE_WITHDRAWAL_ID, SOME_RETURN_HASH, SOME_RETURN_FEE);
  public static final PayoutResult FAILED_RETURN = PayoutResult.failed(SOME_SWEPT_AMOUNT, null, SOME_RETURN_FAILURE);

  public static RecoveryOrder retryOrder(String key) {
    return new RecoveryOrder(key, RecoveryAction.RETRY, SOME_RECOVERY_REASON);
  }

  public static RecoveryOrder refundOrder(String key) {
    return new RecoveryOrder(key, RecoveryAction.REFUND, SOME_RECOVERY_REASON);
  }

  public static Exchange uniqueSweepRefusedExchange() {
    return swept(uniqueSweepingExchange(), FAILED_SWEEP).getLast().exchange();
  }

  public static Exchange uniquePostingRefusedExchange() {
    return posted(uniquePostingExchange(), PostingOutcome.REFUSED).getLast().exchange();
  }

  public static RecoveryOrder returnOrder(String key) {
    return new RecoveryOrder(key, RecoveryAction.RETURN, SOME_RECOVERY_REASON);
  }

  public static String venueReturnReference(UUID exchangeId) {
    return exchangeId + ":VENUE_RETURN_TRIGGERED";
  }

  public static String venueReturnPostingReference(UUID exchangeId) {
    return exchangeId + ":VENUE_RETURN_POSTING_TRIGGERED";
  }

  public static Exchange ordered(Exchange exchange, RecoveryOrder order) {
    return exchange.orderRecovery(order, SOME_SWEEP_CLOCK).exchange();
  }

  public static List<ExchangeChangeResult> retrySteps(Exchange ordered) {
    return new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK));
  }

  public static Exchange retried(Exchange exchange) {
    var ordered = ordered(exchange, retryOrder("retry-" + exchange.stageHistory().size()));
    return new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, SOME_SWEEP_CLOCK)).getLast()
      .exchange();
  }

  public static Exchange sweepPostingRefusedExchange() {
    var posting = sweepPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.REFUSED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange sweepRefusedWithoutRefundAddressExchange() {
    return swept(sweepEntered(screenedExchangeWithoutRefundAddress()).getLast().exchange(), FAILED_SWEEP).getLast()
      .exchange();
  }

  public static Exchange holdingMoveFailedWithAddressExchange() {
    return holdingMoveRefusedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
  }

  public static Exchange orderFailedExchange() {
    return firstOrderSettledExchange(FAILED_ORDER);
  }

  public static Exchange orderFailedWithoutRefundAddressExchange() {
    return orderFailedWithoutRefundAddress(screenedExchangeWithoutRefundAddress());
  }

  public static Exchange uniqueReturnAddressMissingExchange() {
    var ordered = ordered(orderFailedWithoutRefundAddress(uniqueScreenedExchangeWithoutRefundAddress()),
      SOME_RETURN_ORDER);
    return new ExchangeStateUpdater().apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  private static Exchange orderFailedWithoutRefundAddress(Exchange screened) {
    var updater = new ExchangeStateUpdater();
    var swept = swept(sweepEntered(screened).getLast().exchange(), COMPLETED_SWEEP).getLast().exchange();
    var crediting = swept.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var sweepPosting = credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
    var sweepPosted = updater.apply(sweepPosting, sweepPosting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    return settled(ordering(sweepPosted, 1), 1, FAILED_ORDER);
  }

  public static Exchange returnOrderedExchange() {
    return ordered(orderFailedExchange(), SOME_RETURN_ORDER);
  }

  public static Exchange returningExchange() {
    var ordered = returnOrderedExchange();
    return new ExchangeStateUpdater().apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange returnAddressMissingExchange() {
    var ordered = ordered(orderFailedWithoutRefundAddressExchange(), SOME_RETURN_ORDER);
    return new ExchangeStateUpdater().apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange returnAddressHeldExchange() {
    return returnAddressMissingExchange().giveRefundAddress(SOME_HELD_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY)
      .exchange();
  }

  public static Exchange returnSettledExchange(PayoutResult result) {
    var returning = returningExchange();
    return new ExchangeStateUpdater().apply(returning, returning.venueReturnResultSteps(result, SOME_SWEEP_CLOCK))
      .getLast().exchange();
  }

  public static Exchange returnTimedOutExchange() {
    return returningExchange().failVenueReturn(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange returnPostingExchange(PayoutResult completed) {
    return returnSettledExchange(completed).requestVenueReturnPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange returnPostedExchange() {
    var posting = returnPostingExchange(COMPLETED_RETURN);
    return new ExchangeStateUpdater().apply(posting, posting.venueReturnPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange returnPostingFailedExchange() {
    return returnPostingExchange(COMPLETED_RETURN).failVenueReturnPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange uniqueSweepPostingRefusedExchange() {
    var posting = uniqueSweepPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.REFUSED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange uniqueOrderFailedExchange() {
    var posting = uniqueSweepPostingExchange();
    var sweepPosted = new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    return settled(ordering(sweepPosted, 1), 1, FAILED_ORDER);
  }

  public static Exchange uniqueReturnedExchange() {
    var ordered = ordered(uniqueOrderFailedExchange(), SOME_RETURN_ORDER);
    var updater = new ExchangeStateUpdater();
    var returning = updater.apply(ordered, ordered.venueReturnSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var returned = updater.apply(returning, returning.venueReturnResultSteps(COMPLETED_RETURN, SOME_SWEEP_CLOCK))
      .getLast().exchange();
    var posting = returned.requestVenueReturnPosting(SOME_SWEEP_CLOCK).exchange();
    return updater.apply(posting, posting.venueReturnPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast()
      .exchange();
  }

  private static Exchange uniqueSweepPostingExchange() {
    var updater = new ExchangeStateUpdater();
    var swept = swept(uniqueSweepingExchange(), COMPLETED_SWEEP).getLast().exchange();
    var crediting = swept.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    return credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
  }
}
