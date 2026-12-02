package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;

// What a verified vendor webhook may tell us: which transfer to fetch, from which of an Asset's
// wallets (the one holding its Deposit Addresses, or its holding wallet). Nothing else in the
// webhook is used (ADR-0012).
public record TransferNotice(Asset asset, String transferId, WalletSource wallet) {
}
