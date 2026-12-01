package com.cryptoswap.custody.domain.depositaddress.model.events;

import java.util.UUID;

// A request to return the Deposit Address the Exchange holds to the pool.
public record ReleaseDepositAddress(UUID exchangeId) {
}
