package com.cryptoswap.compliance.api.model;

import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecipientAddressScreeningRequest(
  @NotNull UUID exchangeId,
  @NotNull Asset asset,
  @NotBlank @Size(max = 128) String address) {
}
