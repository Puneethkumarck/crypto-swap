package com.cryptoswap.venue.api.model;

import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WatchDepositCommand(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull Asset asset,
  @NotNull @Pattern(regexp = "(0x)?[0-9a-fA-F]{64}") String transactionHash) {
}
