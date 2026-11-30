package com.cryptoswap.custody.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ValidateAddressRequest(@NotNull AssetCode asset, @NotBlank @Size(max = 128) String address) {
}
