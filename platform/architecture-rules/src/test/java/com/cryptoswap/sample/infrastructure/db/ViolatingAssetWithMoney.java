package com.cryptoswap.sample.infrastructure.db;

import com.cryptoswap.sample.domain.common.model.Asset;
import com.cryptoswap.sample.domain.common.model.Money;

public record ViolatingAssetWithMoney(Asset asset, Money price) {
}
