package com.cryptoswap.exchange.api.model;

// A crypto amount as a plain decimal string in its Asset (ADR-0013).
public record CryptoAmountResponse(String value, Asset asset) {
}
