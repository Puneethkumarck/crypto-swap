package com.cryptoswap.venue.domain.depositwatch.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.util.UUID;

public record WatchDeposit(UUID exchangeId, String idempotencyReference, Asset asset, String transactionHash) {
}
