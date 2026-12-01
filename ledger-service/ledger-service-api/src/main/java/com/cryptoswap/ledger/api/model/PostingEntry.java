package com.cryptoswap.ledger.api.model;

import lombok.Builder;
import java.math.BigDecimal;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// One line of a Posting: an amount of one Asset on one side of one account. The amount fits the Ledger's
// DECIMAL(38, 18): at most 20 integer digits and 18 decimal places (no Asset has more).
@Builder(toBuilder = true)
public record PostingEntry(
  @NotNull Account account,
  @NotNull Side side,
  @NotNull Asset asset,
  @NotNull @Positive @Digits(integer = 20, fraction = 18) BigDecimal amount) {
}
