package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.util.UUID;

public record KycDocumentLink(UUID exchangeId, String documentReference, String operator, Instant linkedAt) {
}
