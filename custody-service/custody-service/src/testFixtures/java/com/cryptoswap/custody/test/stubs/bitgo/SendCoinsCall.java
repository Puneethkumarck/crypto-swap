package com.cryptoswap.custody.test.stubs.bitgo;

import org.jspecify.annotations.Nullable;

// A sendcoins call; a null sequenceId matches any, since a transfer's public ID is random.
public record SendCoinsCall(String coin, String walletId, String address, String amount, String walletPassphrase,
  @Nullable String sequenceId) {
}
