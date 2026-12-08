package com.cryptoswap.custody.api.model;

public record DepositAddressPoolResponse(AssetCode asset, int capacity, long remaining) {
}
