package com.cryptoswap.exchange.domain.exchange.model.ledger;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

// One line of a Posting: an amount of one Asset on one side of one account.
public record PostingEntry(LedgerAccount account, EntrySide side, CryptoAmount amount) {

  public PostingEntry {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(amount, "amount");
  }
}
