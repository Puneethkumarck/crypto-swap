package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;

// venue-service's withdrawal result as the domain takes it (#28): the Exchange, the reference and the result. A
// completed result needs its transaction hash and fee; PayoutResult refuses an amount that is not positive, and a fee
// that is negative, in another Asset than the amount or not below it. Anything missing or wrong fails here, and the
// record is dead-lettered at once.
@Mapper
public interface WithdrawalResultMapper {

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  default PayoutSettled toDomain(WithdrawalSettledEvent result) {
    var exchangeId = Objects.requireNonNull(result.exchangeId(), "A withdrawal result has no Exchange ID");
    var reference = Objects.requireNonNull(result.idempotencyReference(), "A withdrawal result has no reference");
    var outcome = Objects.requireNonNull(result.outcome(), "A withdrawal result has no outcome");
    var amount = amountOf("amount", result.amount());
    if (outcome == WithdrawalOutcome.FAILED) {
      return new PayoutSettled(exchangeId, reference, PayoutResult.failed(amount, result.venueWithdrawalReference(),
        result.failureReason()));
    }
    return new PayoutSettled(exchangeId, reference, PayoutResult.completed(amount,
      Objects.requireNonNull(result.venueWithdrawalReference(), "A completed withdrawal result has no Venue reference"),
      Objects.requireNonNull(result.transactionHash(), "A completed withdrawal result has no transaction hash"),
      amountOf("fee", result.fee())));
  }

  private CryptoAmount amountOf(String name, @Nullable CryptoAmountResponse amount) {
    Objects.requireNonNull(amount, () -> "A withdrawal result has no " + name);
    var asset = toDomain(Objects.requireNonNull(amount.asset(), () -> "A withdrawal result's %s has no Asset"
      .formatted(name)));
    return new CryptoAmount(new BigDecimal(Objects.requireNonNull(amount.value(), name)), asset);
  }
}
