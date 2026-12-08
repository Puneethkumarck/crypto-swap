package com.cryptoswap.exchange.domain.exchange.model.core;

public record KycDocumentOrder(String idempotencyKey, String documentReference, String reason) {
}
