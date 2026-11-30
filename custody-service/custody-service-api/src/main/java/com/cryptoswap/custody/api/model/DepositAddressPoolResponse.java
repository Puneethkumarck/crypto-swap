package com.cryptoswap.custody.api.model;

// remaining is how many more Exchanges can be given an address for the Asset now.
public record DepositAddressPoolResponse(AssetCode asset, int capacity, long remaining) {
}
