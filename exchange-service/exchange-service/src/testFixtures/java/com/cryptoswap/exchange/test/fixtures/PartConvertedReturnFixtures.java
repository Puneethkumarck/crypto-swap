package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackEntered;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackPosted;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettled;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueSweepPostingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepEntered;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.UNFILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.ordering;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.posting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import lombok.NoArgsConstructor;

/**
 * Exchanges whose conversion stopped part way: Venue Order 1 sold 0.3 BTC of the 0.5 BTC swept for 4.8 ETH (fee
 * 0.0048 ETH), left 0.19 BTC tradable and posted a 0.01 BTC leftover to Margin.
 */
@NoArgsConstructor(access = PRIVATE)
public final class PartConvertedReturnFixtures {

  public static final CryptoAmount PART_SELL_BACK_AMOUNT = eth("4.7952");
  public static final CryptoAmount PART_UNSOLD = btc("0.19");
  public static final VenueOrderResult SHORT_PART_SELL_BACK = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    PART_SELL_BACK_AMOUNT, eth("0"), eth("0"), btc("0.29"), btc("0.00029"));
  public static final CryptoAmount PART_SHORTFALL = btc("0.02");
  public static final VenueOrderResult EATEN_PART_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    btc("0.3"), btc("0.2"), btc("0.19"), eth("0.01"), eth("0.01"));

  public static Exchange partConvertedExchange() {
    return settled(secondOrderingExchange(), 2, FAILED_ORDER);
  }

  public static Exchange partConvertedAtTheCapExchange() {
    return firstOrderPostedExchange().stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange nothingSoldAtTheCapExchange() {
    return firstOrderSettledExchange(UNFILLED_ORDER).stopAtVenueOrderCap(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange partConvertedWithNothingToSellBackExchange() {
    var eaten = posted(posting(settled(firstOrderingExchange(), 1, EATEN_PART_ORDER), 1), 1);
    return settled(ordering(eaten, 2), 2, FAILED_ORDER);
  }

  public static Exchange partConvertedOrderTimedOutExchange() {
    return secondOrderingExchange().failVenueOrder(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange partConvertedWithoutRefundAddressExchange() {
    var updater = new ExchangeStateUpdater();
    var sweptExchange = swept(sweepEntered(screenedExchangeWithoutRefundAddress()).getLast().exchange(),
      COMPLETED_SWEEP).getLast().exchange();
    var crediting = sweptExchange.requestVenueCredit(SOME_SWEEP_CLOCK).exchange();
    var credited = updater.apply(crediting, crediting.venueCreditSteps(SOME_SWEEP_CLOCK)).getLast().exchange();
    var sweepPosting = credited.requestSweepPosting(SOME_SWEEP_CLOCK).exchange();
    var sweepPosted = updater.apply(sweepPosting, sweepPosting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    var firstPosted = posted(posting(settled(ordering(sweepPosted, 1), 1, PART_FILLED_ORDER), 1), 1);
    return settled(ordering(firstPosted, 2), 2, FAILED_ORDER);
  }

  public static Exchange partSellBackPostedExchange() {
    var selling = sellBackEntered(ordered(partConvertedExchange(), SOME_RETURN_ORDER)).getLast().exchange();
    var settled = sellBackSettled(selling, SHORT_PART_SELL_BACK).getLast().exchange();
    return sellBackPosted(settled.requestSellBackPosting(SOME_SWEEP_CLOCK).exchange(), PostingOutcome.POSTED)
      .getLast().exchange();
  }

  public static Exchange uniquePartConvertedExchange() {
    var posting = uniqueSweepPostingExchange();
    var sweepPosted = new ExchangeStateUpdater().apply(posting, posting.sweepPostingSteps(PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
    var firstPosted = posted(posting(settled(ordering(sweepPosted, 1), 1, PART_FILLED_ORDER), 1), 1);
    return settled(ordering(firstPosted, 2), 2, FAILED_ORDER);
  }
}
