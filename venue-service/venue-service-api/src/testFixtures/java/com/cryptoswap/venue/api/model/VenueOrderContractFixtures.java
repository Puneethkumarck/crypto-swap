package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.Builder;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.util.UUID;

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
