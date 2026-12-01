package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

// The part of BitGo's error answer we read: name, its error code (InsufficientBalance,
// InvalidWalletId). The human-readable error beside it is never passed on.
@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoErrorResponse(@Nullable String name) {
}
