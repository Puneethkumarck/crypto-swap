package com.cryptoswap.exchange.infrastructure.stream;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WriteOffDueEntry(
  String origin,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  Asset asset,
  BigDecimal amount,
  LedgerAccount creditedAccount,
  String reason) {

  public WriteOffDueEntry {
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(creditedAccount, "creditedAccount");
    Objects.requireNonNull(reason, "reason");
  }

  static WriteOffDueEntry of(RecordWriteOff writeOff) {
    return new WriteOffDueEntry(writeOff.origin(), writeOff.exchangeId(), writeOff.depositAddress(),
      writeOff.amount().asset(), writeOff.amount().value(), writeOff.creditedAccount(), writeOff.reason());
  }

  RecordWriteOff toCommand() {
    return new RecordWriteOff(origin, exchangeId, depositAddress, new CryptoAmount(amount, asset), creditedAccount,
      reason);
  }
}
