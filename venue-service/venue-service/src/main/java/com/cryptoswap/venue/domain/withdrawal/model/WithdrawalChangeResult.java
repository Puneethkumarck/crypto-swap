package com.cryptoswap.venue.domain.withdrawal.model;

import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import org.jspecify.annotations.Nullable;

public record WithdrawalChangeResult(Withdrawal withdrawal, @Nullable StateChangedEvent event) {
}
