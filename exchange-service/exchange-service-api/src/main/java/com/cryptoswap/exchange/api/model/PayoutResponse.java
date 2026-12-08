package com.cryptoswap.exchange.api.model;

public record PayoutResponse(String transactionHash, CryptoAmountResponse amount) {
}
