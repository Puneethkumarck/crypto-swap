package com.cryptoswap.exchange.domain.writeoff.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.RecordWriteOff;
import java.util.Objects;
import java.util.UUID;

public record WriteOffDue(UUID publicId, RecordWriteOff writeOff) implements StateChangedEvent {

  public WriteOffDue {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(writeOff, "writeOff");
  }

  public String key() {
    var exchangeId = writeOff.exchangeId();
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(writeOff.depositAddress());
  }
}
