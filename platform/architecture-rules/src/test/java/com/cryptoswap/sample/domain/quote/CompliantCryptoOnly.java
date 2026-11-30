package com.cryptoswap.sample.domain.quote;

import com.cryptoswap.sample.domain.common.model.Asset;
import com.cryptoswap.sample.domain.common.model.CryptoAmount;

public record CompliantCryptoOnly(CryptoAmount deposit, Asset payoutAsset) {
}
