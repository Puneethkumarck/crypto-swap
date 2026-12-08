package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;

public record TransferNotice(Asset asset, String transferId, WalletSource wallet) {
}
