package com.cryptoswap.custody.domain.transfer.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.TransferStateMachineException;
import com.cryptoswap.custody.domain.statemachine.StateMachine;
import com.cryptoswap.custody.domain.statemachine.StateProvider;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One request to move coins out of custody (ADR-0004), recorded under its idempotent reference
// before the custody vendor is asked. SEND_TRIGGERED while it is in flight; SEND_COMPLETED once
// the vendor accepted the send, or SEND_FAILED when nothing was sent, each publishing the result.
// A delivery that asks the vendor holds a claim on it until claimedUntil, so two deliveries never
// ask at once. The publicId is the dedupe key the vendor is given on every attempt. A return holds
// its deposit (returnedDepositTransferId) from just before it is sent until it fails, and the
// database lets one return at a time hold a deposit.
@Builder(toBuilder = true, access = PACKAGE)
public record Transfer(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  String idempotencyReference,
  TransferPurpose purpose,
  @Nullable UUID exchangeId,
  CryptoAmount amount,
  @Nullable String destinationAddress,
  @Nullable String depositTransferId,
  @Nullable String depositAddress,
  @Nullable String returnedDepositTransferId,
  Instant requestedAt,
  @Nullable Instant claimedUntil,
  @Nullable String vendorTransferId,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String failureReason,
  @Nullable Instant settledAt,
  List<StatusHistory> statusHistory) implements StateProvider<Transfer.Status> {

  public enum Status {

    SEND_TRIGGERED, SEND_COMPLETED, SEND_FAILED;

    // The status shown outside custody-service; derived, never stored.
    public ExternalStatus external() {
      return switch (this) {
        case SEND_TRIGGERED -> ExternalStatus.PROCESSING;
        case SEND_COMPLETED -> ExternalStatus.COMPLETED;
        case SEND_FAILED -> ExternalStatus.FAILED;
      };
    }
  }

  public enum ExternalStatus {

    PROCESSING(false), COMPLETED(true), FAILED(true);

    private final boolean finalState;

    ExternalStatus(boolean finalState) {
      this.finalState = finalState;
    }

    // Whether the transfer can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  static final StateMachine<Status, Transfer> STATE_MACHINE = StateMachine.<Status, Transfer>builder()
    .withExceptionProvider(TransferStateMachineException::new)
    .withTransition(Status.SEND_TRIGGERED, Status.SEND_COMPLETED, TransferSettled::of)
    .withTransition(Status.SEND_TRIGGERED, Status.SEND_FAILED, TransferSettled::of)
    .build();

  public Transfer {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(purpose, "purpose");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(requestedAt, "requestedAt");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A transfer has at least one status");
    }
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A transfer is keyed by an Exchange ID or a Deposit Address");
    }
  }

  // Recorded in flight and claimed by the delivery that records it.
  public static Transfer createNew(RequestTransfer request, Clock clock, Duration claim) {
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return Transfer.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .idempotencyReference(request.idempotencyReference())
      .purpose(request.purpose())
      .exchangeId(request.exchangeId())
      .amount(request.amount())
      .destinationAddress(request.destinationAddress())
      .depositTransferId(request.depositTransferId())
      .depositAddress(request.depositAddress())
      .requestedAt(now)
      .claimedUntil(now.plus(claim))
      .statusHistory(List.of(StatusHistory.newStatus(Status.SEND_TRIGGERED, clock, null)))
      .build();
  }

  public Asset asset() {
    return amount.asset();
  }

  // The Kafka key of its result: the Exchange ID, or the Deposit Address of a returned deposit no
  // Exchange holds (ADR-0014).
  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }

  // Whether the request asks for this same transfer. An amount equal in value is the same amount.
  public boolean matches(RequestTransfer request) {
    return purpose == request.purpose() && Objects.equals(exchangeId, request.exchangeId())
      && asset() == request.amount().asset() && amount.value().compareTo(request.amount().value()) == 0
      && Objects.equals(destinationAddress, request.destinationAddress())
      && Objects.equals(depositTransferId, request.depositTransferId())
      && Objects.equals(depositAddress, request.depositAddress());
  }

  public boolean isInFlight() {
    return getCurrentState() == Status.SEND_TRIGGERED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  // Taken by a delivery that will ask the vendor about it, until now plus claim.
  public Transfer claim(Clock clock, Duration claim) {
    refuseUnlessInFlight();
    return toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build();
  }

  // Given up by a delivery whose vendor call did not settle it, so the next one may take it at once.
  public Transfer unclaim() {
    refuseUnlessInFlight();
    return toBuilder().claimedUntil(null).build();
  }

  // Taken by a return before it is sent, so no other return of the deposit is sent.
  public Transfer holdDeposit() {
    refuseUnlessInFlight();
    if (!purpose.returnsDeposit()) {
      throw new IllegalStateException("Transfer %s returns no deposit".formatted(publicId));
    }
    return toBuilder().returnedDepositTransferId(depositTransferId).build();
  }

  public TransferOrder order() {
    return new TransferOrder(publicId.toString(), amount, purpose.source(), destinationAddress);
  }

  // The vendor accepted the send.
  public TransferChangeResult complete(SentTransfer sent, Clock clock) {
    return toBuilder()
      .vendorTransferId(sent.vendorTransferId())
      .transactionHash(sent.transactionHash())
      .networkFee(sent.networkFee())
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(Status.SEND_COMPLETED, clock, null);
  }

  // Nothing was sent, for the reason given. A return lets go of its deposit.
  public TransferChangeResult fail(String reason, Clock clock) {
    return toBuilder()
      .failureReason(reason)
      .returnedDepositTransferId(null)
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(Status.SEND_FAILED, clock, reason);
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private void refuseUnlessInFlight() {
    if (!isInFlight()) {
      throw new TransferStateMachineException(this, Status.SEND_TRIGGERED);
    }
  }

  private TransferChangeResult changeState(Status next, Clock clock, @Nullable String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new TransferChangeResult(changed, action.apply(changed));
  }
}
