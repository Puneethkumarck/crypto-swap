package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

// The payout transfer an Exchange recorded (#28), stored as one JSON value in its row's payout column, as the sweep
// is. Amounts are decimal strings, since a JSON number may be read back as a double and lose digits; the amount, the
// network fee and the amount paid out are all in the one Asset.
public record PayoutJson(
  String reference,
  String amount,
  Asset asset,
  String recipientAddress,
  TransferState state,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable String paidOut,
  @Nullable String failureReason) {
}
