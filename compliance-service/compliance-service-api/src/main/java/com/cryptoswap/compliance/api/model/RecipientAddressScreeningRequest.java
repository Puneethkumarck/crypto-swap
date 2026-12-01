package com.cryptoswap.compliance.api.model;

import lombok.Builder;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// The address must have the shape of an address on the Asset's network, which also bounds its length.
@Builder(toBuilder = true)
@RecipientAddressFormat
public record RecipientAddressScreeningRequest(
  @NotNull UUID exchangeId,
  @NotNull Asset asset,
  @NotBlank String address) {
}
