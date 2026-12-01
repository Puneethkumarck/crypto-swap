package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.util.Objects;

// The debits minus the credits of one account in one Asset, over every Posting.
public record NetBalance(Account account, CryptoAmount debitMinusCredit) {

  public NetBalance {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(debitMinusCredit, "debitMinusCredit");
  }

  public Asset asset() {
    return debitMinusCredit.asset();
  }
}
