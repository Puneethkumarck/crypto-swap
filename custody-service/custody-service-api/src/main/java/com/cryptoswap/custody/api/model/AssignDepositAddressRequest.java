package com.cryptoswap.custody.api.model;

import jakarta.validation.constraints.NotNull;

public record AssignDepositAddressRequest(@NotNull AssetCode asset) {
}
