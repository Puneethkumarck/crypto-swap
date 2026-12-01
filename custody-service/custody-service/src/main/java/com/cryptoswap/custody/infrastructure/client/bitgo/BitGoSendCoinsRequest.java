package com.cryptoswap.custody.infrastructure.client.bitgo;

// BitGo Express's sendcoins body (BitGoJS modules/express/src/typedRoutes/api/v2/sendCoins.ts):
// the amount in base units as a string, the passphrase that decrypts the wallet's key, and the
// sequenceId, of which BitGo confirms one send only.
public record BitGoSendCoinsRequest(String address, String amount, String walletPassphrase, String sequenceId) {

  // The passphrase is a credential: it never appears in a log or an error message.
  @Override
  public String toString() {
    return "BitGoSendCoinsRequest[address=%s, amount=%s, sequenceId=%s]".formatted(address, amount, sequenceId);
  }
}
