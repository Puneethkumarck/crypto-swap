package com.cryptoswap.custody.domain.depositaddress.model.events;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.UUID;

// Give the Exchange a Deposit Address for the Asset; the Exchange ID is the idempotency key
// (ADR-0010).
public record AssignDepositAddressCommand(UUID exchangeId, Asset asset) {
}
