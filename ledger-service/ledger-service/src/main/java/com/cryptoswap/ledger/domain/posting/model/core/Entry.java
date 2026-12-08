package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.util.Objects;

public record Entry(Account account, Side side, CryptoAmount amount) {

  public Entry {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("An entry's amount must be positive, got " + amount.value().toPlainString());
    }
  }

  public CryptoAmount debitMinusCredit() {
    return side == Side.DEBIT ? amount : amount.negate();
  }
}
