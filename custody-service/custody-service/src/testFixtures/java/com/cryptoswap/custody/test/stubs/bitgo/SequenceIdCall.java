package com.cryptoswap.custody.test.stubs.bitgo;

import org.jspecify.annotations.Nullable;

public record SequenceIdCall(String coin, String walletId, @Nullable String sequenceId) {
}
