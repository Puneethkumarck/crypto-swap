package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostedExchange;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.failedVenueOrderSettledEventBuilder;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.filledVenueOrderSettledEventBuilder;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.VenueOrderContractFixtures.VenueOrderSettledEventBuilder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

// The fixtures' Exchange converting its swept 0.5 BTC to ETH on the Venue (#26), at the fixtures' sweep time: Venue
// Orders and their Postings, each requested, completed and failed, and venue-service's results for them. Each walks
// the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class VenueOrderFixtures {

  public static final Duration SOME_VENUE_ORDER_TIMEOUT = Duration.ofMinutes(30);
  public static final VenueOrderCap SOME_VENUE_ORDER_CAP = new VenueOrderCap(5);
  public static final String SOME_BINANCE_ORDER_ID = "12569099453";
  public static final String SOME_ORDER_FAILURE = "Binance refused the order with 400 and code -2010";
  public static final String FIRST_ORDER_REFERENCE = venueOrderReference(SOME_EXCHANGE_ID, 1);
  public static final String SECOND_ORDER_REFERENCE = venueOrderReference(SOME_EXCHANGE_ID, 2);
  public static final String FIRST_ORDER_POSTING_REFERENCE = venueOrderPostingReference(SOME_EXCHANGE_ID, 1);
  public static final String SECOND_ORDER_POSTING_REFERENCE = venueOrderPostingReference(SOME_EXCHANGE_ID, 2);
  // The first order filled in full: 0.5 BTC sold for 8.1234 ETH, of which the Venue took 0.0081234.
  public static final VenueOrderResult FILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0.5"),
    btc("0"), btc("0"), eth("8.1234"), eth("0.0081234"));
  // The first order filled in part: 0.3 BTC sold, 0.2 left, of which 0.19 can still sell and 0.01 cannot.
  public static final VenueOrderResult PART_FILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    btc("0.3"), btc("0.2"), btc("0.19"), eth("4.8"), eth("0.0048"));
  // The first order expired with nothing sold: all of it can still sell.
  public static final VenueOrderResult UNFILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0"),
    btc("0.5"), btc("0.5"), eth("0"), eth("0"));
  // The second order, of the first's 0.19 BTC, filled in full.
  public static final VenueOrderResult FILLED_SECOND_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    btc("0.19"), btc("0"), btc("0"), eth("3.04"), eth("0.00304"));
  public static final VenueOrderResult FAILED_ORDER = VenueOrderResult.failed(SOME_ORDER_FAILURE);

  public static CryptoAmount btc(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.BTC);
  }

  public static CryptoAmount eth(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.ETH);
  }

  // The reference of an Exchange's Venue Order number n: the Exchange ID, the Stage that publishes it and n.
  public static String venueOrderReference(UUID exchangeId, int number) {
    return exchangeId + ":VENUE_ORDER_TRIGGERED:" + number;
  }

  // The reference of the Posting of an Exchange's Venue Order number n.
  public static String venueOrderPostingReference(UUID exchangeId, int number) {
    return exchangeId + ":VENUE_ORDER_POSTING_TRIGGERED:" + number;
  }

  // The request venue-service receives for an Exchange's Venue Order number n: sell the BTC amount for ETH.
  public static PlaceVenueOrderCommand placeOrderCommand(UUID exchangeId, int number, String amount) {
    return new PlaceVenueOrderCommand(exchangeId, venueOrderReference(exchangeId, number),
      com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal(amount), com.cryptoswap.venue.api.model.Asset.ETH);
  }

  // venue-service's result for an Exchange's first Venue Order, sold in part as PART_FILLED_ORDER is: 0.3 of 0.5 BTC
  // sold for 4.8 ETH with a fee of 0.0048 ETH, and 0.19 of the 0.2 BTC unfilled still tradable.
  public static VenueOrderSettledEventBuilder partFilledOrderResult(UUID exchangeId) {
    return filledVenueOrderSettledEventBuilder()
      .exchangeId(exchangeId)
      .idempotencyReference(venueOrderReference(exchangeId, 1))
      .sendAsset(com.cryptoswap.venue.api.model.Asset.BTC)
      .receiveAsset(com.cryptoswap.venue.api.model.Asset.ETH)
      .amount(amountOf("0.5", com.cryptoswap.venue.api.model.Asset.BTC))
      .venueOrderReference(SOME_BINANCE_ORDER_ID)
      .sold(amountOf("0.3", com.cryptoswap.venue.api.model.Asset.BTC))
      .unfilled(amountOf("0.2", com.cryptoswap.venue.api.model.Asset.BTC))
      .tradableRemainder(amountOf("0.19", com.cryptoswap.venue.api.model.Asset.BTC))
      .proceeds(amountOf("4.8", com.cryptoswap.venue.api.model.Asset.ETH))
      .venueFee(amountOf("0.0048", com.cryptoswap.venue.api.model.Asset.ETH))
      .price("16");
  }

  // venue-service's result for an Exchange's second Venue Order, filled as FILLED_SECOND_ORDER is: the 0.19 BTC
  // re-priced sold for 3.04 ETH with a fee of 0.00304 ETH, nothing left.
  public static VenueOrderSettledEventBuilder filledSecondOrderResult(UUID exchangeId) {
    return partFilledOrderResult(exchangeId)
      .idempotencyReference(venueOrderReference(exchangeId, 2))
      .amount(amountOf("0.19", com.cryptoswap.venue.api.model.Asset.BTC))
      .sold(amountOf("0.19", com.cryptoswap.venue.api.model.Asset.BTC))
      .unfilled(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .tradableRemainder(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .proceeds(amountOf("3.04", com.cryptoswap.venue.api.model.Asset.ETH))
      .venueFee(amountOf("0.00304", com.cryptoswap.venue.api.model.Asset.ETH));
  }

  // venue-service's result for an Exchange's Venue Order number n that Binance refused.
  public static VenueOrderSettledEventBuilder failedOrderResult(UUID exchangeId, int number) {
    return failedVenueOrderSettledEventBuilder()
      .exchangeId(exchangeId)
      .idempotencyReference(venueOrderReference(exchangeId, number))
      .sendAsset(com.cryptoswap.venue.api.model.Asset.BTC)
      .receiveAsset(com.cryptoswap.venue.api.model.Asset.ETH)
      .amount(amountOf("0.5", com.cryptoswap.venue.api.model.Asset.BTC))
      .failureReason(SOME_ORDER_FAILURE);
  }

  // The Posting request ledger-service receives for an Exchange's Venue Order number n, with its entries.
  public static PostingRequestedEvent venueOrderPosting(UUID exchangeId, int number, List<PostingEntry> entries) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(venueOrderPostingReference(exchangeId, number))
      .description("Venue Order " + number)
      .entries(entries)
      .build();
  }

  // Every change requesting Venue Order number n makes to the Exchange, as the handler applies them.
  public static List<ExchangeChangeResult> venueOrderRequested(Exchange exchange, int number) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderSteps(number, SOME_SWEEP_CLOCK));
  }

  // Every change venue-service's result for Venue Order number n makes to the Exchange.
  public static List<ExchangeChangeResult> venueOrderSettled(Exchange exchange, int number, VenueOrderResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderResultSteps(number, result,
      SOME_SWEEP_CLOCK));
  }

  // The Exchange once Venue Order number n is requested.
  public static Exchange ordering(Exchange exchange, int number) {
    return venueOrderRequested(exchange, number).getLast().exchange();
  }

  // The Exchange once venue-service's result for Venue Order number n is applied.
  public static Exchange settled(Exchange exchange, int number, VenueOrderResult result) {
    return venueOrderSettled(exchange, number, result).getLast().exchange();
  }

  // The Exchange once Venue Order number n's Posting is requested.
  public static Exchange posting(Exchange exchange, int number) {
    return exchange.requestVenueOrderPosting(number, SOME_SWEEP_CLOCK).exchange();
  }

  // The Exchange once ledger-service recorded Venue Order number n's Posting.
  public static Exchange posted(Exchange exchange, int number) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderPostingSteps(number, PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  // The fixtures' Exchange once its first Venue Order is requested.
  public static Exchange firstOrderingExchange() {
    return ordering(sweepPostedExchange(), 1);
  }

  // The fixtures' Exchange once its first Venue Order completed with the result.
  public static Exchange firstOrderSettledExchange(VenueOrderResult result) {
    return settled(firstOrderingExchange(), 1, result);
  }

  // The fixtures' Exchange once no result for its first Venue Order came in time.
  public static Exchange firstOrderTimedOutExchange() {
    return firstOrderingExchange().failVenueOrder(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once its part-filled first order's Posting is requested.
  public static Exchange firstOrderPostingExchange() {
    return posting(firstOrderSettledExchange(PART_FILLED_ORDER), 1);
  }

  // The fixtures' Exchange once its part-filled first order's Posting was refused or not answered in time.
  public static Exchange firstOrderPostingFailedExchange() {
    return firstOrderPostingExchange().failVenueOrderPosting(SOME_SWEEP_CLOCK).exchange();
  }

  // The fixtures' Exchange once its part-filled first order's Posting is recorded.
  public static Exchange firstOrderPostedExchange() {
    return posted(firstOrderPostingExchange(), 1);
  }

  // The fixtures' Exchange once its second Venue Order, of the first's tradable 0.19 BTC, is requested.
  public static Exchange secondOrderingExchange() {
    return ordering(firstOrderPostedExchange(), 2);
  }
}
