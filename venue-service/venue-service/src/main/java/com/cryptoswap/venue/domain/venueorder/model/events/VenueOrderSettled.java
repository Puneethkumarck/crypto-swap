package com.cryptoswap.venue.domain.venueorder.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VenueOrderSettled(
  UUID publicId,
  UUID exchangeId,
  String idempotencyReference,
  Asset sendAsset,
  Asset receiveAsset,
  CryptoAmount amount,
  boolean completed,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmount sold,
  @Nullable CryptoAmount unfilled,
  @Nullable CryptoAmount proceeds,
  @Nullable CryptoAmount venueFee,
  @Nullable BigDecimal price,
  @Nullable String failureReason,
  Instant settledAt,
  @Nullable CryptoAmount tradableRemainder) implements StateChangedEvent {

  public static VenueOrderSettled of(VenueOrder order) {
    return new VenueOrderSettled(order.publicId(), order.exchangeId(), order.idempotencyReference(),
      order.sendAsset(), order.receiveAsset(), order.amount(),
      order.getCurrentState() == VenueOrder.Status.PLACE_COMPLETED, order.venueOrderReference(), order.sold(),
      order.unfilled(), order.proceeds(), order.venueFee(), order.price(), order.failureReason(),
      Objects.requireNonNull(order.settledAt(), "a settled order has its time"), order.tradableRemainder());
  }
}
