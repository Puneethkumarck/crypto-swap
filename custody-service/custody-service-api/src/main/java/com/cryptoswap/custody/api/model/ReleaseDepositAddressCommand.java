package com.cryptoswap.custody.api.model;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;

// Asks custody-service to return the Deposit Address an Exchange holds to the pool. Published by
// exchange-service on CustodyTopics.DEPOSIT_ADDRESS_RELEASES, keyed by the Exchange ID (ADR-0014).
// The Exchange ID is its idempotent reference: a second release changes nothing, and never frees
// an address assigned to another Exchange since. No result is published.
public record ReleaseDepositAddressCommand(@NotNull UUID exchangeId) {
}
