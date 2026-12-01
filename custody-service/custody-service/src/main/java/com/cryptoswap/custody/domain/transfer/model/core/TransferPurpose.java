package com.cryptoswap.custody.domain.transfer.model.core;

// Why coins leave custody, which decides the wallet they leave from and where they go (ADR-0004).
public enum TransferPurpose {

  SWEEP_TO_VENUE(WalletSource.DEPOSITS), REFUND(WalletSource.DEPOSITS),
  // To the holding wallet's own address, so the request names none.
  MOVE_TO_HOLDING(WalletSource.DEPOSITS), REFUND_FROM_HOLDING(WalletSource.HOLDING),
  // One deposit, named by the vendor's transfer ID and its Deposit Address, with or without an
  // Exchange.
  RETURN_DEPOSIT(WalletSource.DEPOSITS);

  private final WalletSource source;

  TransferPurpose(WalletSource source) {
    this.source = source;
  }

  public WalletSource source() {
    return source;
  }

  public boolean sendsToHolding() {
    return this == MOVE_TO_HOLDING;
  }

  public boolean returnsDeposit() {
    return this == RETURN_DEPOSIT;
  }
}
