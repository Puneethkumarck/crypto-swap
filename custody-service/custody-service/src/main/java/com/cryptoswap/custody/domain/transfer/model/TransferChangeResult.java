package com.cryptoswap.custody.domain.transfer.model;

import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import org.jspecify.annotations.Nullable;

// A changed transfer and the event its change publishes, if any.
public record TransferChangeResult(Transfer transfer, @Nullable StateChangedEvent event) {
}
