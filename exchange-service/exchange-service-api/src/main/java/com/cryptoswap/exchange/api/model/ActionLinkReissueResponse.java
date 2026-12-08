package com.cryptoswap.exchange.api.model;

import java.util.UUID;

public record ActionLinkReissueResponse(UUID exchangeId, ActionLinkOutcome outcome) {
}
