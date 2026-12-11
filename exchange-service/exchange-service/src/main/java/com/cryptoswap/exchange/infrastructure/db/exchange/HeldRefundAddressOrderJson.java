package com.cryptoswap.exchange.infrastructure.db.exchange;

public record HeldRefundAddressOrderJson(String idempotencyKey, String outcome, String refundAddress, String reason) {
}
