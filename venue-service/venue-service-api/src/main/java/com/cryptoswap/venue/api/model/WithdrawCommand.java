package com.cryptoswap.venue.api.model;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record WithdrawCommand(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull Asset asset,
  @NotNull @Positive @Digits(integer = 20, fraction = 18) @DecimalMax("100000000000000000000") BigDecimal amount,
  @NotNull @Pattern(regexp = WithdrawCommand.ADDRESS) String address) {

  public static final String ADDRESS = "[\\x21-\\x7E]{1,128}";
}
