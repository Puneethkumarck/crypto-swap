package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class VenueOrderContractFixtures {

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("5d2c9a51-3c0e-4f6b-9a7e-1f8b2c3d4e5f");
  public static final String SOME_ORDER_REFERENCE = "venue-order-5d2c9a51-1";

  public static final PlaceVenueOrderCommand SELL_ETH_FOR_USDT_COMMAND = placeVenueOrderCommandBuilder().build();

  @Builder(builderMethodName = "newPlaceVenueOrderCommand", builderClassName = "PlaceVenueOrderCommandBuilder")
  private static PlaceVenueOrderCommand placeVenueOrderCommand(UUID exchangeId, String idempotencyReference,
    Asset sendAsset, BigDecimal amount, Asset receiveAsset) {
    return new PlaceVenueOrderCommand(exchangeId, idempotencyReference, sendAsset, amount, receiveAsset);
  }

  // Sells 0.5 ETH for USDT; tests change what matters to them.
  public static PlaceVenueOrderCommandBuilder placeVenueOrderCommandBuilder() {
    return newPlaceVenueOrderCommand()
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyReference(SOME_ORDER_REFERENCE)
      .sendAsset(Asset.ETH)
      .amount(new BigDecimal("0.5"))
      .receiveAsset(Asset.USDT);
  }

  public static final UUID SOME_VENUE_ORDER_ID = UUID.fromString("0193a1b2-7c4d-7e5f-8a9b-0c1d2e3f4a5b");
  public static final String SOME_BINANCE_ORDER_ID = "12569099453";
  public static final Instant SOME_SETTLED_AT = Instant.parse("2026-12-01T10:00:05Z");
  public static final String SOME_FAILURE_REASON = "Binance refused the order with 400 and code -2010";

  @Builder(builderMethodName = "newVenueOrderSettledEvent", builderClassName = "VenueOrderSettledEventBuilder")
  private static VenueOrderSettledEvent venueOrderSettledEvent(UUID venueOrderId, UUID exchangeId,
    String idempotencyReference, Asset sendAsset, Asset receiveAsset, CryptoAmountResponse amount,
    VenueOrderOutcome outcome, @Nullable String venueOrderReference, @Nullable CryptoAmountResponse sold,
    @Nullable CryptoAmountResponse unfilled, @Nullable CryptoAmountResponse proceeds,
    @Nullable CryptoAmountResponse venueFee, @Nullable String price, @Nullable String failureReason,
    Instant settledAt, @Nullable CryptoAmountResponse tradableRemainder) {
    return new VenueOrderSettledEvent(venueOrderId, exchangeId, idempotencyReference, sendAsset, receiveAsset, amount,
      outcome, venueOrderReference, sold, unfilled, proceeds, venueFee, price, failureReason, settledAt,
      tradableRemainder);
  }

  // The result of selling 0.5 ETH for USDT, filled in full: 1500.25 USDT, a fee of 1.500125 USDT, nothing left.
  public static VenueOrderSettledEventBuilder filledVenueOrderSettledEventBuilder() {
    return newVenueOrderSettledEvent()
      .venueOrderId(SOME_VENUE_ORDER_ID)
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyReference(SOME_ORDER_REFERENCE)
      .sendAsset(Asset.ETH)
      .receiveAsset(Asset.USDT)
      .amount(amountOf("0.5", Asset.ETH))
      .outcome(VenueOrderOutcome.COMPLETED)
      .venueOrderReference(SOME_BINANCE_ORDER_ID)
      .sold(amountOf("0.5", Asset.ETH))
      .unfilled(amountOf("0", Asset.ETH))
      .tradableRemainder(amountOf("0", Asset.ETH))
      .proceeds(amountOf("1500.25", Asset.USDT))
      .venueFee(amountOf("1.500125", Asset.USDT))
      .price("3000.5")
      .settledAt(SOME_SETTLED_AT);
  }

  // The result of selling 0.5 ETH for USDT that Binance refused: nothing placed.
  public static VenueOrderSettledEventBuilder failedVenueOrderSettledEventBuilder() {
    return newVenueOrderSettledEvent()
      .venueOrderId(SOME_VENUE_ORDER_ID)
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyReference(SOME_ORDER_REFERENCE)
      .sendAsset(Asset.ETH)
      .receiveAsset(Asset.USDT)
      .amount(amountOf("0.5", Asset.ETH))
      .outcome(VenueOrderOutcome.FAILED)
      .failureReason(SOME_FAILURE_REASON)
      .settledAt(SOME_SETTLED_AT);
  }

  public static CryptoAmountResponse amountOf(String value, Asset asset) {
    return new CryptoAmountResponse(value, asset);
  }

  // An order request for a new Exchange, so tests sharing a broker and a database never see each
  // other's records.
  public static PlaceVenueOrderCommand aNewPlaceVenueOrderCommand(Asset sendAsset, String amount, Asset receiveAsset) {
    var exchangeId = UUID.randomUUID();
    return new PlaceVenueOrderCommand(exchangeId, "venue-order-" + exchangeId, sendAsset, new BigDecimal(amount),
      receiveAsset);
  }
}
