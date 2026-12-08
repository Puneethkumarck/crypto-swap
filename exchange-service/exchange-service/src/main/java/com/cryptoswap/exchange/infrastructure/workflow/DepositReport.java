package com.cryptoswap.exchange.infrastructure.workflow;

sealed interface DepositReport permits DepositSignal, DepositDroppedSignal {

  String transferId();
}
