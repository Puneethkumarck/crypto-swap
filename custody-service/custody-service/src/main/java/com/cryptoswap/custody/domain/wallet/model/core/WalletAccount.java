package com.cryptoswap.custody.domain.wallet.model.core;

// A wallet at the custody vendor. Several Assets can share one: ERC-20 tokens arrive at
// addresses of the Ethereum wallet.
public record WalletAccount(String coin, String walletId) {
}
