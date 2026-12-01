package com.cryptoswap.custody.api.event;

import com.cryptoswap.custody.api.model.AssetCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A deposit custody-service saw at one of its addresses, as the custody vendor's API reports it,
// published when it is first seen and again each time its confirmations rise (ADR-0012,
// ADR-0014). Keyed by the Exchange ID, or by the Deposit Address when no Exchange held the
// address at first sight; then exchangeId is null. The amount is in the Asset actually received,
// which may differ from the Asset the Exchange expects. transferId is the vendor's ID of the
// transfer; one transfer that credits two of our addresses gives two deposits.
public record DepositNotification(
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  int confirmations,
  AssetCode asset,
  BigDecimal amount,
  Instant firstSeenAt) {
}
