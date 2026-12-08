package com.cryptoswap.exchange.infrastructure.db.exchange;

public record RefundAddressOrderJson(String idempotencyKey, String refundAddress, String reason) {
}
