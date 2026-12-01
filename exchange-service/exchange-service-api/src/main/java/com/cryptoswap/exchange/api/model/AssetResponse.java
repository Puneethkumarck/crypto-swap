package com.cryptoswap.exchange.api.model;

// An Asset with the network it is sent on and the decimal places an amount of it may have.
public record AssetResponse(Asset asset, Network network, int decimals) {
}
