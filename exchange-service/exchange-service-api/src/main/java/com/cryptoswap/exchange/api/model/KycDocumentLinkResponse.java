package com.cryptoswap.exchange.api.model;

import java.util.UUID;

public record KycDocumentLinkResponse(UUID exchangeId, String documentReference) {
}
