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
  public static final VenueOrderResult FILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0.5"),
    btc("0"), btc("0"), eth("8.1234"), eth("0.0081234"));
  public static final VenueOrderResult PART_FILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    btc("0.3"), btc("0.2"), btc("0.19"), eth("4.8"), eth("0.0048"));
  public static final VenueOrderResult UNFILLED_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID, btc("0"),
    btc("0.5"), btc("0.5"), eth("0"), eth("0"));
  public static final VenueOrderResult FILLED_SECOND_ORDER = VenueOrderResult.completed(SOME_BINANCE_ORDER_ID,
    btc("0.19"), btc("0"), btc("0"), eth("3.04"), eth("0.00304"));
  public static final VenueOrderResult FAILED_ORDER = VenueOrderResult.failed(SOME_ORDER_FAILURE);

  public static CryptoAmount btc(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.BTC);
  }

  public static CryptoAmount eth(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.ETH);
  }

  public static String venueOrderReference(UUID exchangeId, int number) {
    return exchangeId + ":VENUE_ORDER_TRIGGERED:" + number;
  }

  public static String venueOrderPostingReference(UUID exchangeId, int number) {
    return exchangeId + ":VENUE_ORDER_POSTING_TRIGGERED:" + number;
  }

  public static PlaceVenueOrderCommand placeOrderCommand(UUID exchangeId, int number, String amount) {
    return new PlaceVenueOrderCommand(exchangeId, venueOrderReference(exchangeId, number),
      com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal(amount), com.cryptoswap.venue.api.model.Asset.ETH);
  }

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

  public static PlaceVenueOrderCommand sellBackCommand(UUID exchangeId, int number, String amount) {
    return new PlaceVenueOrderCommand(exchangeId, venueOrderReference(exchangeId, number),
      com.cryptoswap.venue.api.model.Asset.ETH, new BigDecimal(amount), com.cryptoswap.venue.api.model.Asset.BTC);
  }

  public static VenueOrderSettledEventBuilder sellBackResult(UUID exchangeId, int number, String amount) {
    return partFilledOrderResult(exchangeId)
      .idempotencyReference(venueOrderReference(exchangeId, number))
      .sendAsset(com.cryptoswap.venue.api.model.Asset.ETH)
      .receiveAsset(com.cryptoswap.venue.api.model.Asset.BTC)
      .amount(amountOf(amount, com.cryptoswap.venue.api.model.Asset.ETH))
      .sold(amountOf(amount, com.cryptoswap.venue.api.model.Asset.ETH))
      .unfilled(amountOf("0", com.cryptoswap.venue.api.model.Asset.ETH))
      .tradableRemainder(amountOf("0", com.cryptoswap.venue.api.model.Asset.ETH))
      .proceeds(amountOf("0.49", com.cryptoswap.venue.api.model.Asset.BTC))
      .venueFee(amountOf("0.0005", com.cryptoswap.venue.api.model.Asset.BTC))
      .price("0.0604");
  }

  public static VenueOrderSettledEventBuilder failedOrderResult(UUID exchangeId, int number) {
    return failedVenueOrderSettledEventBuilder()
      .exchangeId(exchangeId)
      .idempotencyReference(venueOrderReference(exchangeId, number))
      .sendAsset(com.cryptoswap.venue.api.model.Asset.BTC)
      .receiveAsset(com.cryptoswap.venue.api.model.Asset.ETH)
      .amount(amountOf("0.5", com.cryptoswap.venue.api.model.Asset.BTC))
      .failureReason(SOME_ORDER_FAILURE);
  }

  public static PostingRequestedEvent venueOrderPosting(UUID exchangeId, int number, List<PostingEntry> entries) {
    return postingRequestedEventBuilder()
      .exchangeId(exchangeId)
      .reference(venueOrderPostingReference(exchangeId, number))
      .description("Venue Order " + number)
      .entries(entries)
      .build();
  }

  public static List<ExchangeChangeResult> venueOrderRequested(Exchange exchange, int number) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderSteps(number, SOME_SWEEP_CLOCK));
  }

  public static List<ExchangeChangeResult> venueOrderSettled(Exchange exchange, int number, VenueOrderResult result) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderResultSteps(number, result,
      SOME_SWEEP_CLOCK));
  }

  public static Exchange ordering(Exchange exchange, int number) {
    return venueOrderRequested(exchange, number).getLast().exchange();
  }

  public static Exchange settled(Exchange exchange, int number, VenueOrderResult result) {
    return venueOrderSettled(exchange, number, result).getLast().exchange();
  }

  public static Exchange posting(Exchange exchange, int number) {
    return exchange.requestVenueOrderPosting(number, SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange posted(Exchange exchange, int number) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueOrderPostingSteps(number, PostingOutcome.POSTED,
      SOME_SWEEP_CLOCK)).getLast().exchange();
  }

  public static Exchange firstOrderingExchange() {
    return ordering(sweepPostedExchange(), 1);
  }

  public static Exchange firstOrderSettledExchange(VenueOrderResult result) {
    return settled(firstOrderingExchange(), 1, result);
  }

  public static Exchange firstOrderTimedOutExchange() {
    return firstOrderingExchange().failVenueOrder(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange firstOrderPostingExchange() {
    return posting(firstOrderSettledExchange(PART_FILLED_ORDER), 1);
  }

  public static Exchange firstOrderPostingFailedExchange() {
    return firstOrderPostingExchange().failVenueOrderPosting(SOME_SWEEP_CLOCK).exchange();
  }

  public static Exchange firstOrderPostedExchange() {
    return posted(firstOrderPostingExchange(), 1);
  }

  public static Exchange secondOrderingExchange() {
    return ordering(firstOrderPostedExchange(), 2);
  }
}
