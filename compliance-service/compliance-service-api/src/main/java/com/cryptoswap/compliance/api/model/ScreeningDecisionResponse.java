package com.cryptoswap.compliance.api.model;

import java.util.UUID;

public record ScreeningDecisionResponse(UUID exchangeId, Decision decision) {
}
