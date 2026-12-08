package com.cryptoswap.custody.domain.transfer.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.TransferPurposeException;
import com.cryptoswap.custody.domain.exceptions.TransferRuleViolationException;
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
  @Nullable Instant sendAttemptedAt,
  @Nullable String pendingApprovalId,
  @Nullable String vendorTransferId,
  @Nullable String sentToAddress,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String failureReason,
  @Nullable Instant acceptedAt,
  @Nullable Instant overdueAlertedAt,
  int overdueAlertAttempts,
  @Nullable Instant settledAt,
  List<StatusHistory> statusHistory) implements StateProvider<Transfer.Status> {

  public enum Status {

    SEND_TRIGGERED, SEND_COMPLETED, SEND_FAILED, CONFIRMATION_COMPLETED, CONFIRMATION_FAILED;

    public ExternalStatus external() {
      return switch (this) {
        case SEND_TRIGGERED, SEND_COMPLETED -> ExternalStatus.PROCESSING;
        case CONFIRMATION_COMPLETED -> ExternalStatus.COMPLETED;
        case SEND_FAILED, CONFIRMATION_FAILED -> ExternalStatus.FAILED;
      };
    }
  }

  public enum ExternalStatus {

    PROCESSING(false), COMPLETED(true), FAILED(true);

    private final boolean finalState;

    ExternalStatus(boolean finalState) {
      this.finalState = finalState;
    }

    public boolean isFinalState() {
      return finalState;
    }
  }

  public static final int MAX_REASON_LENGTH = 255;
  private static final String CUT = "...";

  static final StateMachine<Status, Transfer> STATE_MACHINE = StateMachine.<Status, Transfer>builder()
    .withExceptionProvider(TransferStateMachineException::new)
    .withTransition(Status.SEND_TRIGGERED, Status.SEND_COMPLETED, StateMachine.noAction())
    .withTransition(Status.SEND_TRIGGERED, Status.SEND_FAILED, TransferSettled::of)
    .withTransition(Status.SEND_COMPLETED, Status.CONFIRMATION_COMPLETED, TransferSettled::of)
    .withTransition(Status.SEND_COMPLETED, Status.CONFIRMATION_FAILED, TransferSettled::of)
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

  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }

  public boolean matches(RequestTransfer request) {
    return purpose == request.purpose() && Objects.equals(exchangeId, request.exchangeId())
      && isSameAmountAs(request.amount())
      && Objects.equals(destinationAddress, request.destinationAddress())
      && Objects.equals(depositTransferId, request.depositTransferId())
      && Objects.equals(depositAddress, request.depositAddress());
  }

  private boolean isSameAmountAs(CryptoAmount other) {
    return asset() == other.asset() && amount.value().compareTo(other.value()) == 0;
  }

  public boolean awaitsSend() {
    return getCurrentState() == Status.SEND_TRIGGERED;
  }

  public boolean isAccepted() {
    return getCurrentState() == Status.SEND_COMPLETED;
  }

  public boolean isSettled() {
    return getCurrentState().external().isFinalState();
  }

  public boolean isFailed() {
    return getCurrentState().external() == ExternalStatus.FAILED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  public boolean sendAttempted() {
    return sendAttemptedAt != null;
  }

  public TransferChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  public TransferChangeResult unclaim() {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  public TransferChangeResult holdDeposit() {
    refuseUnlessAwaitingSend();
    if (!purpose.returnsDeposit()) {
      throw TransferPurposeException.returnsNoDeposit(publicId);
    }
    return withoutEvent(toBuilder().returnedDepositTransferId(depositTransferId).build());
  }

  public boolean awaitingApproval() {
    return pendingApprovalId != null;
  }

  public TransferChangeResult forgetSendAttempt() {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().sendAttemptedAt(null).build());
  }

  public TransferChangeResult recordAwaitingApproval(String approvalId) {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().pendingApprovalId(approvalId).build());
  }

  public TransferChangeResult recordSendAttempt(Clock clock, Duration claim) {
    refuseUnlessAwaitingSend();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var firstAttemptAt = sendAttemptedAt != null ? sendAttemptedAt : now;
    return withoutEvent(toBuilder().sendAttemptedAt(firstAttemptAt).claimedUntil(now.plus(claim)).build());
  }

  public @Nullable String reportedDestination() {
    return sentToAddress != null && !isFailed() ? sentToAddress : destinationAddress;
  }

  public TransferOrder order() {
    return new TransferOrder(publicId.toString(), amount, purpose.source(), destinationAddress);
  }

  public TransferChangeResult report(SentTransfer sent, Clock clock) {
    if (awaitsSend()) {
      var accepted = sent(sent).acceptedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).claimedUntil(null).build()
        .changeState(Status.SEND_COMPLETED, clock, null);
      return sent.confirmed() ? accepted.transfer().report(sent, clock) : accepted;
    }
    if (!isAccepted()) {
      throw TransferRuleViolationException.notAccepted(this);
    }
    if (sent.confirmed()) {
      return sent(sent).settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build()
        .changeState(Status.CONFIRMATION_COMPLETED, clock, null);
    }
    if (recorded(sent)) {
      return withoutEvent(this);
    }
    var replacementRecorded = sent(sent).build();
    return withoutEvent(replacementRecorded);
  }

  public boolean recordedSend(String sendId, @Nullable String sendHash) {
    return sendId.equals(vendorTransferId) || (sendHash != null && sendHash.equals(transactionHash));
  }

  public boolean recorded(SentTransfer sent) {
    return sent.vendorTransferId().equals(vendorTransferId) && sent.transactionHash().equals(transactionHash);
  }

  private TransferBuilder sent(SentTransfer sent) {
    return toBuilder()
      .vendorTransferId(sent.vendorTransferId())
      .transactionHash(sent.transactionHash())
      .sentToAddress(sent.destinationAddress() != null ? sent.destinationAddress() : sentToAddress)
      .networkFee(sent.networkFee());
  }

  public TransferChangeResult fail(String reason, Clock clock) {
    return failed(reason, clock, Status.SEND_FAILED);
  }

  public TransferChangeResult failOnChain(String reason, Clock clock) {
    return failed(reason, clock, Status.CONFIRMATION_FAILED);
  }

  private TransferChangeResult failed(String reason, Clock clock, Status next) {
    var bounded = bounded(reason);
    return toBuilder()
      .failureReason(bounded)
      .returnedDepositTransferId(null)
      .settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS))
      .claimedUntil(null)
      .build()
      .changeState(next, clock, bounded);
  }

  public TransferChangeResult markOverdueAlerted(Clock clock) {
    if (!isAccepted()) {
      throw TransferRuleViolationException.notAccepted(this);
    }
    return withoutEvent(toBuilder().overdueAlertedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build());
  }

  public TransferChangeResult countFailedOverdueAlert() {
    if (!isAccepted()) {
      throw TransferRuleViolationException.notAccepted(this);
    }
    return withoutEvent(toBuilder().overdueAlertAttempts(overdueAlertAttempts + 1).build());
  }

  public boolean overdueAlertGivenUp(int maxAttempts) {
    return overdueAlertAttempts >= maxAttempts;
  }

  static String bounded(String reason) {
    if (reason.length() <= MAX_REASON_LENGTH) {
      return reason;
    }
    var end = MAX_REASON_LENGTH - CUT.length();
    if (Character.isHighSurrogate(reason.charAt(end - 1))) {
      end--;
    }
    return reason.substring(0, end) + CUT;
  }

  @Override
  public UUID getIdentifier() {
    return publicId;
  }

  @Override
  public Status getCurrentState() {
    return statusHistory.getLast().status();
  }

  private void refuseUnlessAwaitingSend() {
    if (!awaitsSend()) {
      throw TransferRuleViolationException.notInFlight(this);
    }
  }

  private static TransferChangeResult withoutEvent(Transfer transfer) {
    return new TransferChangeResult(transfer, null);
  }

  private TransferChangeResult changeState(Status next, Clock clock, @Nullable String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new TransferChangeResult(changed, action.apply(changed));
  }
}
