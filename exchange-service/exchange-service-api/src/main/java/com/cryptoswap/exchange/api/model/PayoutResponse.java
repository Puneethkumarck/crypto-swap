package com.cryptoswap.exchange.api.model;

// The payout of an Exchange as a Guest sees it, once the Venue confirmed it: the transaction's hash on the chain of the
// receive Asset, and the amount the Guest received, the amount withdrawn less the network fee (#28).
public record PayoutResponse(String transactionHash, CryptoAmountResponse amount) {
}
