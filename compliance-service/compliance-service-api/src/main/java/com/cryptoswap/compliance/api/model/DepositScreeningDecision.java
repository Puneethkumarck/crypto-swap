package com.cryptoswap.compliance.api.model;

import java.util.UUID;

// Published by compliance-service on the deposit screening result topic, keyed by the Exchange ID, once per
// request reference. It carries only the decision, never the vendor's result.
public record DepositScreeningDecision(UUID exchangeId, String reference, Decision decision) {
}
