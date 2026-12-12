package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.UUID;

public interface RecipientScreening {

  ScreeningDecision screen(UUID exchangeId, Asset asset, String recipientAddress);
}
