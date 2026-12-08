package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;

public record KycDocumentLinkResponse(UUID exchangeId, String documentReference, String operator, Instant linkedAt) {
}
