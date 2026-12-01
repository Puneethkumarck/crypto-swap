package com.cryptoswap.venue.domain.depositwatch.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.util.UUID;

// A request to report when the Venue credits the deposit swept to it in the transaction.
public record WatchDeposit(UUID exchangeId, String idempotencyReference, Asset asset, String transactionHash) {
}
