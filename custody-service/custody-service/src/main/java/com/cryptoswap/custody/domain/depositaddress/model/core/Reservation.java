package com.cryptoswap.custody.domain.depositaddress.model.core;

import java.time.Instant;

public sealed interface Reservation {

  record Assigned(DepositAddress depositAddress) implements Reservation {
  }

  record Claimed(DepositAddress slot) implements Reservation {
  }

  record InProgress(Instant claimedUntil) implements Reservation {
  }
}
