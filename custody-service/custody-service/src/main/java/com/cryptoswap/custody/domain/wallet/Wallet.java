package com.cryptoswap.custody.domain.wallet;

import com.cryptoswap.custody.domain.common.model.Asset;

// Our own interface to the custody vendor, so the vendor can be replaced (ADR-0004). Both
// methods throw WalletServerException when the vendor fails or cannot be reached,
// WalletClientException when it refuses the request, and WalletResponseException when its
// answer breaks the contract.
public interface Wallet {

  String issueDepositAddress(Asset asset);

  boolean isValidAddress(Asset asset, String address);
}
