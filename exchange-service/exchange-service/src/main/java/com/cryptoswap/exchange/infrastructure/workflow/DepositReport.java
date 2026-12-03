package com.cryptoswap.exchange.infrastructure.workflow;

// What custody-service reports about a deposit's transfer: seen with its confirmations, or dropped (#76). The
// Exchange Workflow applies both in the order it receives them.
sealed interface DepositReport permits DepositSignal, DepositDroppedSignal {

  String transferId();
}
