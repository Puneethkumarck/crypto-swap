package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// custody-service's deposit notification for the fixtures' 0.5 BTC deposit, as custody-service publishes it on
// its deposit notification topic (#17). The JSON is written by the test's own mapper, as custody-service's is.
@NoArgsConstructor(access = PRIVATE)
public final class DepositNotificationFixtures {

  public static final Instant SOME_FIRST_SEEN_AT = Instant.parse("2026-12-02T11:15:30.123456Z");
  public static final Instant SOME_DROPPED_AT = Instant.parse("2026-12-02T11:45:00.654321Z");

  // The fixtures' deposit for this Exchange, with this many confirmations.
  public static DepositNotification depositNotification(@Nullable UUID exchangeId, int confirmations) {
    return depositNotification(exchangeId, SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, confirmations);
  }

  // custody-service's drop of the fixtures' deposit for this Exchange (#76).
  public static DepositDroppedNotification depositDroppedNotification(@Nullable UUID exchangeId) {
    return depositDroppedNotification(exchangeId, SOME_TRANSFER_ID);
  }

  public static DepositDroppedNotification depositDroppedNotification(@Nullable UUID exchangeId,
    String transferId) {
    return new DepositDroppedNotification(exchangeId, SOME_DEPOSIT_ADDRESS, transferId, SOME_TRANSACTION_HASH,
      AssetCode.BTC, new BigDecimal("0.5"), SOME_DROPPED_AT);
  }

  public static DepositNotification depositNotification(@Nullable UUID exchangeId, String transferId,
    String transactionHash, int confirmations) {
    return new DepositNotification(exchangeId, SOME_DEPOSIT_ADDRESS, transferId, transactionHash, confirmations,
      AssetCode.BTC, new BigDecimal("0.5"), SOME_FIRST_SEEN_AT);
  }
}
