package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.convertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutEntered;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import lombok.NoArgsConstructor;
import java.util.List;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class ConvertedReturnFixtures {

  public static final CryptoAmount SOME_SELL_BACK_AMOUNT = eth("8.1152766");
  public static final CryptoAmount SOME_SELL_BACK_REMAINDER = eth("3.1152766");
  public static final CryptoAmount SOME_SHORTFALL = btc("0.01");
  public static final CryptoAmount SOME_SURPLUS = btc("0.01");
  public static final String SHORTFALL_REASON = "Converted deposit returned for less than it was swept";
  public static final VenueOrderResult SHORT_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    SOME_SELL_BACK_AMOUNT, eth("0"), eth("0"), btc("0.49"), btc("0.0005"));
  public static final VenueOrderResult SURPLUS_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    SOME_SELL_BACK_AMOUNT, eth("0"), eth("0"), btc("0.51"), btc("0.0005"));
  public static final VenueOrderResult EVEN_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    SOME_SELL_BACK_AMOUNT, eth("0"), eth("0"), btc("0.5"), btc("0.0005"));
  public static final VenueOrderResult PART_FILLED_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    eth("5"), SOME_SELL_BACK_REMAINDER, SOME_SELL_BACK_REMAINDER, btc("0.3"), btc("0.0003"));
  public static final VenueOrderResult REMAINDER_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    SOME_SELL_BACK_REMAINDER, eth("0"), eth("0"), btc("0.19"), btc("0.0002"));
  public static final VenueOrderResult UNFILLED_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    eth("0"), SOME_SELL_BACK_AMOUNT, SOME_SELL_BACK_AMOUNT, btc("0"), btc("0"));

  public static String shortfallOrigin(UUID exchangeId) {
    return exchangeId + ":VENUE_RETURN_SHORTFALL";
  }

  public static String surplusPostingReference(UUID exchangeId) {
    return exchangeId + ":VENUE_RETURN_SURPLUS_POSTING_TRIGGERED";
  }

  public static Exchange sellBackOrderedExchange() {
    return ordered(payoutRefusedExchange(), SOME_RETURN_ORDER);
  }

  public static Exchange nothingPaidOutExchange() {
    return convertedExchange().stopPayout(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange nothingToSellBackExchange() {
    var eaten = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0.5"), btc("0"), btc("0"), eth("0.01"),
      eth("0.01"));
    return posted(posting(firstOrderSettledExchange(eaten), 1), 1).stopPayout(SOME_SWEEP_CLOCK).exchange();
  }

  public static List<ExchangeChangeResult> sellBackEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sellBackSteps(SOME_SWEEP_CLOCK));
  }

  public static Exchange sellingBackExchange() {
    return sellBackEntered(sellBackOrderedExchange()).getLast().exchange();
  }

  public static List<ExchangeChangeResult> sellBackSettled(Exchange exchange, VenueOrderResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sellBackResultSteps(result, SOME_SWEEP_CLOCK));
  }

  public static Exchange sellBackSettledExchange(VenueOrderResult result) {
    return sellBackSettled(sellingBackExchange(), result).getLast().exchange();
  }

  public static Exchange sellBackTimedOutExchange() {
    return sellingBackExchange().failSellBack(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange sellBackPostingExchange(VenueOrderResult result) {
    return sellBackSettledExchange(result).requestSellBackPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static List<ExchangeChangeResult> sellBackPosted(Exchange exchange, PostingOutcome outcome) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sellBackPostingSteps(
      exchange.sellBackPostingReference(), outcome, SOME_SWEEP_CLOCK));
  }

  public static Exchange sellBackPostedExchange(VenueOrderResult result) {
    return sellBackPosted(sellBackPostingExchange(result), PostingOutcome.POSTED).getLast().exchange();
  }

  public static Exchange sellBackPostingFailedExchange() {
    return sellBackPostingExchange(SHORT_SELL_BACK).failSellBackPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static List<ExchangeChangeResult> soldBackSettled(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.sellBackSettlementSteps(SOME_SWEEP_CLOCK));
  }

  public static Exchange shortfallPendingExchange() {
    return soldBackSettled(sellBackPostedExchange(SHORT_SELL_BACK)).getLast().exchange();
  }

  public static Exchange shortfallSettledExchange(boolean posted) {
    return shortfallSettled(shortfallPendingExchange(), posted);
  }

  public static Exchange shortfallSettled(Exchange pending, boolean posted) {
    return new ExchangeStateUpdater().apply(pending, pending.shortfallResultSteps(pending.shortfallOrigin(), posted,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange surplusPostingExchange() {
    return soldBackSettled(sellBackPostedExchange(SURPLUS_SELL_BACK)).getLast().exchange();
  }

  public static Exchange surplusPostedExchange() {
    var posting = surplusPostingExchange();
    return new ExchangeStateUpdater().apply(posting, posting.surplusPostingSteps(posting.surplusPostingReference(),
      PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange surplusPostingFailedExchange() {
    return surplusPostingExchange().failSurplusPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange payoutRefusedWithoutRefundAddressExchange() {
    var updater = new ExchangeStateUpdater();
    var sweptExchange = swept(sweepEntered(screenedExchangeWithoutRefundAddress()).getLast().exchange(),
      COMPLETED_SWEEP).getLast().exchange();
    var crediting = sweptExchange.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var sweepPosting = credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
    var sweepPosted = updater.apply(sweepPosting, sweepPosting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    var converted = posted(posting(settled(ordering(sweepPosted, 1), 1, FILLED_ORDER), 1), 1);
    return paidOut(payoutEntered(converted).getLast().exchange(), FAILED_PAYOUT).getLast().exchange();
  }

  public static Exchange convertedReturnAddressMissingExchange() {
    return sellBackEntered(ordered(payoutRefusedWithoutRefundAddressExchange(), SOME_RETURN_ORDER)).getLast()
      .exchange();
  }
}
