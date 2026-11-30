package com.cryptoswap.custody.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ValidateAddressRequest(@NotNull AssetCode asset, @NotBlank String address) {
}
