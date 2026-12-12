package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class PayoutFixtures {

  public static final Duration SOME_PAYOUT_TIMEOUT = Duration.ofHours(2);
  public static final String SOME_BINANCE_WITHDRAWAL_ID = "b6ae22b3aa844210a7041aee7589627c";
  public static final String SOME_PAYOUT_HASH = "0x9fc76417374aa880d4449a1f7f31ec597f00b1f6f3dd2d66f4c9c6c445836d8b";
  public static final String SOME_PAYOUT_FAILURE = "Binance refused the withdrawal with 400 and code -4026";
  public static final CryptoAmount SOME_PAYOUT_AMOUNT = eth("8.07470021");
  public static final CryptoAmount SOME_PAYOUT_FEE = eth("0.0004");
  public static final CryptoAmount SOME_PAID_OUT = eth("8.07430021");
  public static final CryptoAmount SOME_PAYOUT_VENUE_FEES = eth("0.0081234");
  public static final CryptoAmount SOME_PAYOUT_MARGIN = eth("0.04057639");
  public static final String SOME_PAYOUT_REFERENCE = payoutReference(SOME_EXCHANGE_ID);
  public static final String SOME_PAYOUT_POSTING_REFERENCE = payoutPostingReference(SOME_EXCHANGE_ID);
  public static final PayoutResult COMPLETED_PAYOUT = PayoutResult.completed(SOME_PAYOUT_AMOUNT,
    SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE);
  public static final CryptoAmount TWO_ORDERS_PAYOUT_AMOUNT = eth("7.7929992");
  public static final PayoutResult COMPLETED_TWO_ORDERS_PAYOUT = PayoutResult.completed(TWO_ORDERS_PAYOUT_AMOUNT,
    SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE);
  public static final PayoutResult FAILED_PAYOUT = PayoutResult.failed(SOME_PAYOUT_AMOUNT, null,
    SOME_PAYOUT_FAILURE);

  public static PayoutTransfer completedPayoutTransfer() {
    return PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)
      .settled(COMPLETED_PAYOUT);
  }

  public static PayoutTransfer failedPayoutTransfer() {
    return PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)
      .settled(FAILED_PAYOUT);
  }

  public static String payoutReference(UUID exchangeId) {
    return exchangeId + ":PAYOUT_TRIGGERED";
  }

  public static String payoutPostingReference(UUID exchangeId) {
    return exchangeId + ":PAYOUT_POSTING_TRIGGERED";
  }

  public static WithdrawCommand withdrawCommand(UUID exchangeId, String amount, String address) {
    return new WithdrawCommand(exchangeId, payoutReference(exchangeId), com.cryptoswap.venue.api.model.Asset.ETH,
      new BigDecimal(amount), address);
  }

  public static WithdrawalSettledEvent completedWithdrawal(UUID exchangeId, String amount, String fee) {
    return new WithdrawalSettledEvent(UUID.randomUUID(), exchangeId, payoutReference(exchangeId), ethAmount(amount),
      SOME_RECIPIENT_ADDRESS, WithdrawalOutcome.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH,
      ethAmount(fee), null, Instant.parse("2026-12-02T11:00:00Z"));
  }

  public static WithdrawalSettledEvent failedWithdrawal(UUID exchangeId, String amount) {
    return new WithdrawalSettledEvent(UUID.randomUUID(), exchangeId, payoutReference(exchangeId), ethAmount(amount),
      SOME_RECIPIENT_ADDRESS, WithdrawalOutcome.FAILED, null, null, null, SOME_PAYOUT_FAILURE,
      Instant.parse("2026-12-02T11:00:00Z"));
  }

  public static CryptoAmountResponse ethAmount(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.venue.api.model.Asset.ETH);
  }

  public static PostingRequestedEvent payoutPosting(UUID exchangeId, String paidOut, String fee, String venueFees,
    String margin) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(payoutPostingReference(exchangeId))
      .description("Payout to the Guest")
      .entries(List.of(
        ethEntry(Account.OWED_TO_GUESTS, Side.DEBIT, paidOut), ethEntry(Account.VENUE, Side.CREDIT, paidOut),
        ethEntry(Account.NETWORK_FEES, Side.DEBIT, fee), ethEntry(Account.VENUE, Side.CREDIT, fee),
        ethEntry(Account.OWED_TO_GUESTS, Side.DEBIT, fee), ethEntry(Account.NETWORK_FEES, Side.CREDIT, fee),
        ethEntry(Account.OWED_TO_GUESTS, Side.DEBIT, venueFees), ethEntry(Account.VENUE_FEES, Side.CREDIT, venueFees),
        ethEntry(Account.OWED_TO_GUESTS, Side.DEBIT, margin), ethEntry(Account.MARGIN, Side.CREDIT, margin)))
      .build();
  }

  public static PostingEntry ethEntry(Account account, Side side, String amount) {
    return new PostingEntry(account, side, com.cryptoswap.ledger.api.model.Asset.ETH, new BigDecimal(amount));
  }

  public static Exchange convertedExchange() {
    return posted(posting(firstOrderSettledExchange(FILLED_ORDER), 1), 1);
  }

  public static Exchange uniquePayingOutExchange() {
    var updater = new ExchangeStateUpdater();
    var screened = screened(uniqueScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
    var swept = swept(sweepEntered(screened).getLast().exchange(), COMPLETED_SWEEP).getLast().exchange();
    var crediting = swept.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var sweepPosting = credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
    var sweepPosted = updater.apply(sweepPosting, sweepPosting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    var converted = posted(posting(settled(ordering(sweepPosted, 1), 1, FILLED_ORDER), 1), 1);
    return payoutEntered(converted).getLast().exchange();
  }

  public static List<ExchangeChangeResult> payoutEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.payoutSteps(exchange.payoutAmount(SOME_MARGIN),
      SOME_SWEEP_CLOCK));
  }

  public static List<ExchangeChangeResult> paidOut(Exchange exchange, PayoutResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.payoutResultSteps(result, SOME_SWEEP_CLOCK));
  }

  public static Exchange payingOutExchange() {
    return payoutEntered(convertedExchange()).getLast().exchange();
  }

  public static Exchange paidOutExchange() {
    return paidOut(payingOutExchange(), COMPLETED_PAYOUT).getLast().exchange();
  }

  public static Exchange twoOrdersConvertedExchange() {
    return posted(posting(settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER), 2), 2);
  }

  public static Exchange twoOrdersPaidOutExchange() {
    return paidOut(payoutEntered(twoOrdersConvertedExchange()).getLast().exchange(), COMPLETED_TWO_ORDERS_PAYOUT)
      .getLast().exchange();
  }

  public static Exchange payoutTimedOutExchange() {
    return payingOutExchange().failPayout(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange uniquePayoutRefusedExchange() {
    return paidOut(uniquePayingOutExchange(), FAILED_PAYOUT).getLast().exchange();
  }

  public static Exchange uniquePayoutTimedOutExchange() {
    return uniquePayingOutExchange().failPayout(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange payoutRefusedExchange() {
    return paidOut(payingOutExchange(), FAILED_PAYOUT).getLast().exchange();
  }

  public static Exchange payoutPostingExchange() {
    return paidOutExchange().requestPayoutPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange payoutPostingFailedExchange() {
    return payoutPostingExchange().failPayoutPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange payoutPostedExchange() {
    return new ExchangeStateUpdater().apply(payoutPostingExchange(),
      payoutPostingExchange().payoutPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast().exchange();
  }
}
