package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueOrderOutcome;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;

// venue-service's Venue Order result as the domain takes it (#26): the Exchange, the reference and the result. A
// completed result needs every figure, tradableRemainder included, those sold, left unfilled and still tradable in
// the Asset sent and the proceeds and fee in the Asset received; VenueOrderResult refuses a negative figure and more
// tradable than unfilled. Anything missing or wrong fails here, and the record is dead-lettered at once.
@Mapper
public interface VenueOrderResultMapper {

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  default VenueOrderSettled toDomain(VenueOrderSettledEvent result) {
    var exchangeId = Objects.requireNonNull(result.exchangeId(), "A Venue Order result has no Exchange ID");
    var reference = Objects.requireNonNull(result.idempotencyReference(), "A Venue Order result has no reference");
    var outcome = Objects.requireNonNull(result.outcome(), "A Venue Order result has no outcome");
    if (outcome == VenueOrderOutcome.FAILED) {
      return new VenueOrderSettled(exchangeId, reference, VenueOrderResult.failed(result.failureReason()));
    }
    var sent = toDomain(Objects.requireNonNull(result.sendAsset(), "A Venue Order result has no send Asset"));
    var received = toDomain(Objects.requireNonNull(result.receiveAsset(),
      "A Venue Order result has no receive Asset"));
    return new VenueOrderSettled(exchangeId, reference, VenueOrderResult.completed(
      Objects.requireNonNull(result.venueOrderReference(), "A completed Venue Order result has no Venue reference"),
      amountOf("sold", result.sold(), sent), amountOf("unfilled", result.unfilled(), sent),
      amountOf("tradableRemainder", result.tradableRemainder(), sent),
      amountOf("proceeds", result.proceeds(), received), amountOf("venueFee", result.venueFee(), received)));
  }

  private CryptoAmount amountOf(String name, @Nullable CryptoAmountResponse amount, Asset expected) {
    Objects.requireNonNull(amount, () -> "A completed Venue Order result has no " + name);
    var asset = toDomain(Objects.requireNonNull(amount.asset(), () -> "A Venue Order result's %s has no Asset"
      .formatted(name)));
    if (asset != expected) {
      throw new IllegalArgumentException("A Venue Order result's %s is in %s, not %s".formatted(name, asset,
        expected));
    }
    return new CryptoAmount(new BigDecimal(Objects.requireNonNull(amount.value(), name)), asset);
  }
}
