package com.cryptoswap.compliance.api.model;

import lombok.Builder;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Builder(toBuilder = true)
@RecipientAddressFormat
public record RecipientAddressScreeningRequest(
  @NotNull UUID exchangeId,
  @NotNull Asset asset,
  @NotBlank String address) {
}
