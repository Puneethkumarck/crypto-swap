package com.cryptoswap.exchange.domain.writeoff.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record RecordWriteOff(
  String origin,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  CryptoAmount amount,
  LedgerAccount creditedAccount,
  String reason) {

  public static final int MAX_ORIGIN_LENGTH = 128;
  public static final int MAX_REASON_LENGTH = 255;
  public static final int MAX_DEPOSIT_ADDRESS_LENGTH = 128;

  public RecordWriteOff {
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(creditedAccount, "creditedAccount");
    Objects.requireNonNull(reason, "reason");
    if (origin.isBlank() || origin.length() > MAX_ORIGIN_LENGTH) {
      throw new IllegalArgumentException("A write-off's origin is 1 to %d characters, got %d"
        .formatted(MAX_ORIGIN_LENGTH, origin.length()));
    }
    if (reason.isBlank() || reason.length() > MAX_REASON_LENGTH) {
      throw new IllegalArgumentException("A write-off's reason is 1 to %d characters, got %d"
        .formatted(MAX_REASON_LENGTH, reason.length()));
    }
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A write-off names an Exchange or a Deposit Address");
    }
    if (depositAddress != null && (depositAddress.isBlank()
      || depositAddress.length() > MAX_DEPOSIT_ADDRESS_LENGTH)) {
      throw new IllegalArgumentException("A write-off's Deposit Address is 1 to %d characters"
        .formatted(MAX_DEPOSIT_ADDRESS_LENGTH));
    }
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A write-off's amount is positive, got %s".formatted(amount));
    }
    if (creditedAccount == LedgerAccount.LOSSES) {
      throw new IllegalArgumentException("A write-off debits LOSSES and credits another account");
    }
  }
}
