package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Objects;

// The debits minus the credits of one account in one Asset, over every Posting.
public record NetBalance(Account account, Asset asset, BigDecimal debitMinusCredit) {

  public NetBalance {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(debitMinusCredit, "debitMinusCredit");
  }
}
