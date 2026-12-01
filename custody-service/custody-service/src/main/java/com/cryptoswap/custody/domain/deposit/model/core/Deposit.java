package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.github.f4b6a3.uuid.UuidCreator;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One vendor transfer's credit to one address of our wallet, with the confirmations its last
// deposit notification carried. The Exchange ID is the one that held the address when the
// deposit was first seen, null when none did, and never changes. It has no lifecycle beyond a
// confirmation count that only rises, so it carries no status. Its instants are kept to the
// microsecond, as the database stores them, so a notification carries the same firstSeenAt
// whether it was made before or after the deposit was read back.
public record Deposit(
  UUID id,
  String transferId,
  String address,
  @Nullable UUID exchangeId,
  CryptoAmount amount,
  String transactionHash,
  int confirmations,
  Instant firstSeenAt,
  Instant updatedAt,
  @Nullable Long version) {

  public static Deposit firstSeen(IncomingTransfer transfer, Credit credit, @Nullable UUID exchangeId, Clock clock) {
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return new Deposit(UuidCreator.getTimeOrderedEpoch(), transfer.transferId(), credit.address(), exchangeId,
      credit.amount(), transfer.transactionHash(), transfer.confirmations(), now, now, null);
  }

  // The deposit as the vendor now reports it, when it has gained confirmations since the last
  // notification; empty when it has not, so a replay or a late, older report changes nothing.
  public Optional<Deposit> confirmedFurther(IncomingTransfer transfer, Credit credit, Clock clock) {
    if (transfer.confirmations() <= confirmations) {
      return Optional.empty();
    }
    return Optional.of(new Deposit(id, transferId, address, exchangeId, credit.amount(),
      transfer.transactionHash(), transfer.confirmations(), firstSeenAt,
      clock.instant().truncatedTo(ChronoUnit.MICROS), version));
  }

  public DepositNotified notified() {
    return new DepositNotified(exchangeId, address, transferId, transactionHash, confirmations, amount, firstSeenAt);
  }
}
