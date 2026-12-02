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

// One request to move coins out of custody (ADR-0004), recorded under its idempotent reference
// before the custody vendor is asked. SEND_TRIGGERED until the vendor answers the send, and
// SEND_FAILED when nothing was sent. SEND_COMPLETED once the vendor accepted the send, which then
// waits for its confirmation on chain: CONFIRMATION_COMPLETED when the vendor reports it
// confirmed, CONFIRMATION_FAILED when it reports it failed. Each of the three final states
// publishes the one result; SEND_COMPLETED publishes nothing (#85). acceptedAt is when the vendor
// accepted the send, and overdueAlertedAt when an operator was alerted that it had not confirmed,
// while overdueAlertAttempts counts the overdue job's failed attempts to record that alert.
// A delivery that asks the vendor holds a claim on it until claimedUntil, so two deliveries never
// ask at once. The publicId is the dedupe key the vendor is given on every attempt. sendAttemptedAt
// is committed just before the first send is asked for: from then on only the vendor's own record
// of the send may fail the transfer. A return holds its deposit (returnedDepositTransferId) from
// just before it is sent until it fails, and the database lets one return at a time hold a deposit.
// sentToAddress is where the vendor sent the coins: the request's destination, or the holding
// wallet's address for a move to it. pendingApprovalId is set when the vendor holds the send for
// an approval: it is never sent again, only looked up.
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

    // The status shown outside custody-service; derived, never stored.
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

    // Whether the transfer can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  // The length of the failure_reason and status history reason columns.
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

  // Whether the vendor has yet to answer its send: only then may a delivery claim it and send.
  public boolean awaitsSend() {
    return getCurrentState() == Status.SEND_TRIGGERED;
  }

  // Whether the vendor accepted its send, which has not confirmed or failed on chain yet.
  public boolean isAccepted() {
    return getCurrentState() == Status.SEND_COMPLETED;
  }

  // Whether its one result was published.
  public boolean isSettled() {
    return getCurrentState().external().isFinalState();
  }

  // Whether its result says nothing was sent, so a return no longer holds its deposit.
  public boolean isFailed() {
    return getCurrentState().external() == ExternalStatus.FAILED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  // Whether an earlier delivery may have asked the vendor to send it.
  public boolean sendAttempted() {
    return sendAttemptedAt != null;
  }

  // Taken by a delivery that will ask the vendor about it, until now plus claim.
  public TransferChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  // Given up by a delivery whose vendor call did not settle it, so the next one may take it at once.
  public TransferChangeResult unclaim() {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  // Taken by a return before it is sent, so no other return of the deposit is sent.
  public TransferChangeResult holdDeposit() {
    refuseUnlessAwaitingSend();
    if (!purpose.returnsDeposit()) {
      throw TransferPurposeException.returnsNoDeposit(publicId);
    }
    return withoutEvent(toBuilder().returnedDepositTransferId(depositTransferId).build());
  }

  // Whether the vendor holds a send of it for an approval.
  public boolean awaitingApproval() {
    return pendingApprovalId != null;
  }

  // The vendor did not take this delivery's send (it could not be reached, or limited us), and no
  // earlier delivery attempted one: the next delivery's send is a first attempt again.
  public TransferChangeResult forgetSendAttempt() {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().sendAttemptedAt(null).build());
  }

  // The vendor holds the send for an approval.
  public TransferChangeResult recordAwaitingApproval(String approvalId) {
    refuseUnlessAwaitingSend();
    return withoutEvent(toBuilder().pendingApprovalId(approvalId).build());
  }

  // Marked just before the vendor is asked to send, and claimed again for the whole send. The
  // first attempt's time is kept.
  public TransferChangeResult recordSendAttempt(Clock clock, Duration claim) {
    refuseUnlessAwaitingSend();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return withoutEvent(toBuilder().sendAttemptedAt(sendAttemptedAt != null ? sendAttemptedAt : now)
      .claimedUntil(now.plus(claim)).build());
  }

  // Where the coins went once the vendor sent them, or where the request asked them to go. A
  // failed transfer reports the request's destination: none for a move to the holding wallet.
  public @Nullable String reportedDestination() {
    return sentToAddress != null && !isFailed() ? sentToAddress : destinationAddress;
  }

  public TransferOrder order() {
    return new TransferOrder(publicId.toString(), amount, purpose.source(), destinationAddress);
  }

  // What the vendor reports about the send. A send that awaited the vendor's answer is accepted,
  // and completed too when the vendor reports it confirmed already. An accepted send completes once
  // confirmed; until then a report under another transfer ID or hash (a replacement) is recorded,
  // and the same report changes nothing. Only a confirmed send publishes the completed result.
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
    return withoutEvent(sent(sent).build());
  }

  // Whether the vendor's send with this transfer ID or hash is the send recorded for it, not one
  // its recorded send replaced.
  public boolean recordedSend(String sendId, @Nullable String sendHash) {
    return sendId.equals(vendorTransferId) || (sendHash != null && sendHash.equals(transactionHash));
  }

  // Whether the report names the send as recorded.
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

  // Nothing was sent, for the reason given, cut to MAX_REASON_LENGTH so it can always be stored. A
  // return lets go of its deposit.
  public TransferChangeResult fail(String reason, Clock clock) {
    return failed(reason, clock, Status.SEND_FAILED);
  }

  // The send the vendor accepted did not move the coins on chain (failed, rejected or removed
  // before it was reported confirmed). A return lets go of its deposit.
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

  // An operator was alerted that the accepted send has not confirmed in time; it stays in flight.
  public TransferChangeResult markOverdueAlerted(Clock clock) {
    if (!isAccepted()) {
      throw TransferRuleViolationException.notAccepted(this);
    }
    return withoutEvent(toBuilder().overdueAlertedAt(clock.instant().truncatedTo(ChronoUnit.MICROS)).build());
  }

  // The overdue job failed to record its alert on this accepted send once more.
  public TransferChangeResult countFailedOverdueAlert() {
    if (!isAccepted()) {
      throw TransferRuleViolationException.notAccepted(this);
    }
    return withoutEvent(toBuilder().overdueAlertAttempts(overdueAlertAttempts + 1).build());
  }

  // Whether the overdue job has tried maxAttempts times to record its alert, and alerts no more.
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
