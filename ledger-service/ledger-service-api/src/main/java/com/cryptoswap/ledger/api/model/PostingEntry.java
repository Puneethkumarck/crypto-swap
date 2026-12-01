package com.cryptoswap.ledger.api.model;

import lombok.Builder;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// One line of a Posting: an amount of one Asset on one side of one account.
@Builder(toBuilder = true)
public record PostingEntry(
  @NotNull Account account,
  @NotNull Side side,
  @NotNull Asset asset,
  @NotNull @Positive BigDecimal amount) {
}
