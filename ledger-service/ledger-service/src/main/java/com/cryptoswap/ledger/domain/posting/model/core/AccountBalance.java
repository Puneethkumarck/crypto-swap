package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.Objects;

// The balance of one account in one Asset, on the account's normal side and written with the Asset's decimals: a
// positive custody or Venue balance is what we hold, and compares digit for digit with the vendor's own balance.
public record AccountBalance(Account account, CryptoAmount balance) {

  public AccountBalance {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(balance, "balance");
  }

  public static AccountBalance of(Account account, Asset asset, BigDecimal debitMinusCredit) {
    return of(account, new CryptoAmount(debitMinusCredit, asset));
  }

  public static AccountBalance of(Account account, CryptoAmount net) {
    var onNormalSide = account.normalSide() == Side.DEBIT ? net : net.negate();
    return new AccountBalance(account, onNormalSide.toAssetScale());
  }

  public Asset asset() {
    return balance.asset();
  }
}
