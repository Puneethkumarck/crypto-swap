package com.cryptoswap.custody.domain.deposit.model;

import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import org.jspecify.annotations.Nullable;

public record DepositChangeResult(Deposit deposit, @Nullable StateChangedEvent event) {
}
