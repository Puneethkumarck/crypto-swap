package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;

// The custody vendor's current estimate of the network fee for one transfer of asset, in
// feeAsset, the Asset the fee is paid in: ETH for every Ethereum Asset.
public record NetworkFeeResponse(AssetCode asset, AssetCode feeAsset, BigDecimal fee) {
}
