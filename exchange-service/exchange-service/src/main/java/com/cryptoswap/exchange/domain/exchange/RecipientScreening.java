package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.UUID;

// Screens a Recipient Address under an Exchange ID (compliance-service) and answers its policy's decision.
public interface RecipientScreening {

  ScreeningDecision screen(UUID exchangeId, Asset asset, String recipientAddress);
}
