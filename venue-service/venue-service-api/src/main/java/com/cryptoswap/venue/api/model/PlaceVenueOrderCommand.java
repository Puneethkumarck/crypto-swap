package com.cryptoswap.venue.api.model;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Asks venue-service to place one Venue Order for an Exchange (ADR-0002): sell the amount of sendAsset
// for receiveAsset at the market price. Published by exchange-service on VenueTopics.PLACE_ORDER_COMMANDS,
// keyed by the Exchange ID (ADR-0014). The idempotent reference names this request: a redelivery is
// placed once, and the same reference with another order is refused. venue-service also dead-letters
// a request whose two Assets are the same or whose amount has more decimal places than sendAsset.
public record PlaceVenueOrderCommand(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull Asset sendAsset,
  @NotNull @Positive @Digits(integer = 20, fraction = 18) @DecimalMax("100000000000000000000") BigDecimal amount,
  @NotNull Asset receiveAsset) {
}
