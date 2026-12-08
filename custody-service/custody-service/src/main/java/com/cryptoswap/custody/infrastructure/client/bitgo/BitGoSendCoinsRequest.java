package com.cryptoswap.custody.infrastructure.client.bitgo;

public record BitGoSendCoinsRequest(String address, String amount, String walletPassphrase, String sequenceId) {

  @Override
  public String toString() {
    return "BitGoSendCoinsRequest[address=%s, amount=%s, sequenceId=%s]".formatted(address, amount, sequenceId);
  }
}
