package com.cryptoswap.custody.domain.depositaddress.model.core;

import java.time.Instant;

// What the first step of an assignment found, under the Asset's pool lock.
public sealed interface Reservation {

  // The Exchange holds an address: its own already, or a free one just assigned.
  record Assigned(DepositAddress depositAddress) implements Reservation {
  }

  // A slot is committed to the Exchange; this request asks the custody vendor for its address.
  record Claimed(DepositAddress slot) implements Reservation {
  }

  // Another request is asking the custody vendor for this Exchange's address until then.
  record InProgress(Instant claimedUntil) implements Reservation {
  }
}
