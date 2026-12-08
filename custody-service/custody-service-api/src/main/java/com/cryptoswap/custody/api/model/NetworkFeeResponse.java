package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;

public record NetworkFeeResponse(AssetCode asset, AssetCode feeAsset, BigDecimal fee) {
}
