package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;

// What a verified vendor webhook may tell us: which transfer to fetch, from which Asset's
// wallet. Nothing else in the webhook is used (ADR-0012).
public record TransferNotice(Asset asset, String transferId) {
}
