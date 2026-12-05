package com.cryptoswap.exchange.api.model;

import java.util.UUID;

// The answer to an operator's reissue of an action link (#43): the Exchange and what became of the email. It never
// carries the token, its hash or the link.
public record ActionLinkReissueResponse(UUID exchangeId, ActionLinkOutcome outcome) {
}
