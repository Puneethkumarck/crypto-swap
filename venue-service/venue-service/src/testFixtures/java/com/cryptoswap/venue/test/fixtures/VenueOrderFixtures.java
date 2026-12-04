package com.cryptoswap.venue.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.StatusHistory;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class VenueOrderFixtures {

  public static final Instant REQUESTED_AT = Instant.parse("2026-12-01T10:00:00Z");
  public static final Clock REQUEST_CLOCK = Clock.fixed(REQUESTED_AT, ZoneOffset.UTC);
  public static final Duration CLAIM = Duration.ofSeconds(30);
  // A moment after a claim taken at REQUESTED_AT has ended.
  public static final Clock CLAIM_ENDED_CLOCK = Clock.fixed(REQUESTED_AT.plus(CLAIM).plusSeconds(1), ZoneOffset.UTC);
  public static final Instant SETTLED_AT = Instant.parse("2026-12-01T10:00:05Z");
  public static final Clock SETTLE_CLOCK = Clock.fixed(SETTLED_AT, ZoneOffset.UTC);
  public static final UUID EXCHANGE_ID = UUID.fromString("5d2c9a51-3c0e-4f6b-9a7e-1f8b2c3d4e5f");
  public static final String REFERENCE = "venue-order-" + EXCHANGE_ID + "-1";
  // The first entry of an order recorded at REQUESTED_AT.
  public static final StatusHistory TRIGGERED_AT_REQUEST = new StatusHistory(VenueOrder.Status.PLACE_TRIGGERED,
    REQUESTED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null);
  public static final String VENUE_ORDER_REFERENCE = "12569099453";
  // 0.5 ETH sold on ETHUSDT in two trades, with their commissions in USDT.
  public static final VenueFill SOME_FILL = new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal("0.5"),
    new BigDecimal("1500.25"), new BigDecimal("1.500125"), BigDecimal.ZERO);
  public static final String SOME_REJECTION = "Binance refused the order with 400 and code -2010";

  // A market order under a new client order ID, selling the amount of the send Asset.
  public static MarketOrder marketOrder(Asset send, String amount, Asset receive) {
    return new MarketOrder(UUID.randomUUID().toString(), new Pair(send, receive),
      new CryptoAmount(new BigDecimal(amount), send));
  }

  // A fill of the order VENUE_ORDER_REFERENCE names, with nothing left a further order could sell.
  public static VenueFill venueFill(String sold, String proceeds, String fee) {
    return venueFill(sold, proceeds, fee, "0");
  }

  // A fill of the order VENUE_ORDER_REFERENCE names, leaving the tradable remainder.
  public static VenueFill venueFill(String sold, String proceeds, String fee, String tradableRemainder) {
    return new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal(sold), new BigDecimal(proceeds), new BigDecimal(fee),
      new BigDecimal(tradableRemainder));
  }

  @Builder(builderMethodName = "placeVenueOrderBuilder", builderClassName = "PlaceVenueOrderBuilder")
  private static PlaceVenueOrder placeVenueOrder(UUID exchangeId, String idempotencyReference, CryptoAmount amount,
    Asset receiveAsset) {
    return new PlaceVenueOrder(exchangeId, idempotencyReference, amount, receiveAsset);
  }

  // Sells 0.5 ETH for USDT.
  public static PlaceVenueOrderBuilder aPlaceVenueOrder() {
    return placeVenueOrderBuilder().exchangeId(EXCHANGE_ID).idempotencyReference(REFERENCE)
      .amount(new CryptoAmount(new BigDecimal("0.5"), Asset.ETH)).receiveAsset(Asset.USDT);
  }

  public static final PlaceVenueOrder SELL_ETH_FOR_USDT = aPlaceVenueOrder().build();

  // An order recorded and claimed at REQUESTED_AT.
  public static VenueOrder newOrder(PlaceVenueOrder request) {
    return VenueOrder.createNew(request, REQUEST_CLOCK, CLAIM);
  }

  public static VenueOrder newOrder() {
    return newOrder(SELL_ETH_FOR_USDT);
  }

  // An order whose placement an earlier delivery attempted, and whose claim has ended.
  public static VenueOrder attemptedOrder(PlaceVenueOrder request) {
    return newOrder(request).recordPlacementAttempt(REQUEST_CLOCK, CLAIM).venueOrder();
  }

  public static VenueOrder completedOrder() {
    return newOrder().complete(SOME_FILL, SETTLE_CLOCK).venueOrder();
  }

  public static VenueOrder failedOrder() {
    return newOrder().fail(SOME_REJECTION, SETTLE_CLOCK).venueOrder();
  }
}
