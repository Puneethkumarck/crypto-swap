package com.cryptoswap.exchange.domain.unassigneddeposit.model;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import org.jspecify.annotations.Nullable;

public record UnassignedDepositChangeResult(UnassignedDeposit unassignedDeposit, @Nullable StateChangedEvent event) {
}
