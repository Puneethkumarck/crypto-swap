package com.cryptoswap.custody.domain.wallet.model.core;

// A transfer webhook the custody vendor holds on a wallet that calls our webhook route. It fires
// when a transfer reaches confirmations. id and url are the vendor's, as it lists them, so the
// webhook can be removed.
public record TransferWebhook(String id, String url, int confirmations, Condition condition) {

  // USABLE: it delivers every transfer we need from the wallet. SUSPENDED: the vendor no longer
  // calls it, and a suspended webhook cannot be resumed, only replaced. MISSING_TOKENS: active, but
  // it does not fire for the token transfers of a wallet that holds a token Asset.
  public enum Condition {
    USABLE, SUSPENDED, MISSING_TOKENS
  }

  public boolean usable() {
    return condition == Condition.USABLE;
  }
}
