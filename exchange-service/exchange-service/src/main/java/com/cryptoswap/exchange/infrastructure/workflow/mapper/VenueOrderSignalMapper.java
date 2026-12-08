package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.exchange.infrastructure.workflow.VenueOrderSignal;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;

@Mapper
public interface VenueOrderSignalMapper {

  default VenueOrderSignal toSignal(String reference, VenueOrderResult result) {
    var sold = result.sold();
    var proceeds = result.proceeds();
    return new VenueOrderSignal(reference, result.outcome(), result.venueOrderReference(),
      sold == null ? null : sold.asset(), valueOf(sold), valueOf(result.unfilled()),
      valueOf(result.tradableRemainder()), proceeds == null ? null : proceeds.asset(), valueOf(proceeds),
      valueOf(result.venueFee()), result.failureReason());
  }

  default VenueOrderResult toResult(VenueOrderSignal signal) {
    return new VenueOrderResult(signal.outcome(), signal.venueOrderReference(),
      amountOf(signal.sold(), signal.sendAsset()), amountOf(signal.unfilled(), signal.sendAsset()),
      amountOf(signal.tradableRemainder(), signal.sendAsset()), amountOf(signal.proceeds(), signal.receiveAsset()),
      amountOf(signal.venueFee(), signal.receiveAsset()), signal.failureReason());
  }

  private static @Nullable BigDecimal valueOf(@Nullable CryptoAmount amount) {
    return amount == null ? null : amount.value();
  }

  private static @Nullable CryptoAmount amountOf(@Nullable BigDecimal value, @Nullable Asset asset) {
    return value == null || asset == null ? null : new CryptoAmount(value, asset);
  }
}
