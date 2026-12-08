package com.cryptoswap.compliance.api.model;

import java.util.UUID;

public record DepositScreeningDecision(UUID exchangeId, String reference, Decision decision) {
}
