package com.cryptoswap.venue.api.model;

// A crypto amount as a decimal string in its Asset (ADR-0013).
public record CryptoAmountResponse(String value, Asset asset) {
}
