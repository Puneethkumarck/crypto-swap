package com.cryptoswap.compliance.api.model;

import java.util.UUID;

public record AddressScreeningDecision(UUID exchangeId, String reference, Decision decision) {
}
