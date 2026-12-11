package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import java.util.UUID;

public interface ExtraDepositWorkflowSignals {

  void changed(UUID exchangeId, String transferId);

  void postingResult(UUID exchangeId, String transferId, String reference, PostingOutcome outcome);

  void transferResult(UUID exchangeId, String transferId, String reference, TransferResult result);
}
