package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.UUID;

// Reaches an Exchange's Workflow, whose Workflow ID is the Exchange ID (ADR-0024).
public interface ExchangeWorkflowSignals {

  // Hands the Workflow a deposit. A Workflow that has closed takes nothing and that is not a failure; throws
  // ExchangeWorkflowNotStartedException when the Workflow has not started yet, so the caller tries again later.
  void depositSeen(UUID exchangeId, SeenDeposit deposit);
}
