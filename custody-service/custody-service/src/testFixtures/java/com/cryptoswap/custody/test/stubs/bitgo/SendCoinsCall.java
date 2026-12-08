package com.cryptoswap.custody.test.stubs.bitgo;

import org.jspecify.annotations.Nullable;

public record SendCoinsCall(String coin, String walletId, String address, String amount, String walletPassphrase,
  @Nullable String sequenceId) {
}
