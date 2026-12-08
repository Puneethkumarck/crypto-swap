package com.cryptoswap.custody.domain.transfer.model.core;

public enum TransferPurpose {

  SWEEP_TO_VENUE(WalletSource.DEPOSITS), REFUND(WalletSource.DEPOSITS), MOVE_TO_HOLDING(
    WalletSource.DEPOSITS), REFUND_FROM_HOLDING(WalletSource.HOLDING), RETURN_DEPOSIT(WalletSource.DEPOSITS);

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
