package com.cryptoswap.custody.test.stubs.bitgo;

import org.jspecify.annotations.Nullable;

// A look-up of a send by its sequenceId; a null sequenceId matches any.
public record SequenceIdCall(String coin, String walletId, @Nullable String sequenceId) {
}
