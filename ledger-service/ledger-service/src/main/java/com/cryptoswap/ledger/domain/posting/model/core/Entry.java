package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.util.Objects;

// One line of a Posting: a positive amount of one Asset on one side of one account.
public record Entry(Account account, Side side, CryptoAmount amount) {

  public Entry {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("An entry's amount must be positive, got " + amount.value().toPlainString());
    }
  }

  // The entry's effect on debits minus credits of its account.
  public CryptoAmount debitMinusCredit() {
    return side == Side.DEBIT ? amount : amount.negate();
  }
}
