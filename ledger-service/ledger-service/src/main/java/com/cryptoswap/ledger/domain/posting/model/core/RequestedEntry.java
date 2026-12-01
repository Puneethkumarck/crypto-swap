package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Objects;

// An entry as a requester sent it, before its amount is checked against its Asset's decimals.
public record RequestedEntry(Account account, Side side, Asset asset, BigDecimal amount) {

  public RequestedEntry {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(amount, "amount");
  }
}
