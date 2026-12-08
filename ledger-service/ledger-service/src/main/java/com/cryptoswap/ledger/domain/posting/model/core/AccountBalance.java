package com.cryptoswap.ledger.domain.posting.model.core;

import com.cryptoswap.ledger.domain.common.model.Asset;
import com.cryptoswap.ledger.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.Objects;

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
