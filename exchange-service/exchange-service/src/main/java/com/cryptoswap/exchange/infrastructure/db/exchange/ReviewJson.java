package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;

public record ReviewJson(String idempotencyKey, ReviewOutcome outcome, String reason, String decidedAt) {
}
