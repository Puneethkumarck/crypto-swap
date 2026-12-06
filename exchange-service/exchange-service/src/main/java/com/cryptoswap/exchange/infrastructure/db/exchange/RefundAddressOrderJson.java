package com.cryptoswap.exchange.infrastructure.db.exchange;

// One operator's Refund Address order (#42), an element of the JSON array in its row's refund_address_orders column.
public record RefundAddressOrderJson(String idempotencyKey, String refundAddress, String reason) {
}
