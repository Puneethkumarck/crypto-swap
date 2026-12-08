package com.cryptoswap.ledger.api.model;

import lombok.Builder;
import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Builder(toBuilder = true)
public record PostingEntry(
  @NotNull Account account,
  @NotNull Side side,
  @NotNull Asset asset,
  @NotNull @Positive @DecimalMax("99999999999999999999.999999999999999999") @Digits(integer = 20, fraction = 18) BigDecimal amount) {
}
