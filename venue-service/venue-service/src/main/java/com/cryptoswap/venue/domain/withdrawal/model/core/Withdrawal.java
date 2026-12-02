package com.cryptoswap.venue.domain.withdrawal.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRuleViolationException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalStateMachineException;
import com.cryptoswap.venue.domain.statemachine.StateMachine;
import com.cryptoswap.venue.domain.statemachine.StateProvider;
import com.cryptoswap.venue.domain.withdrawal.model.WithdrawalChangeResult;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One request to withdraw an Exchange's coins from the Venue to an address (ADR-0002), recorded
// under its idempotent reference before the Venue is asked. Two asynchronous steps: the send, until
// the Venue accepts the withdrawal (CONFIRMATION_TRIGGERED) or refuses it (SEND_FAILED); then the
// confirmation, until the Venue reports it completed or failed, or the poll parks it after
// maxFailedChecks failures specific to it (ADR-0021). The publicId is the withdrawOrderId the Venue is
// given on every send and look-up. A delivery that sends holds a claim on it until claimedUntil
// (ADR-0022). sendAttemptedAt is the first send's time, committed just before the Venue is asked:
// from then on the withdrawal is looked up before it is sent again, and the Venue's history is asked
// in a window anchored there.
@Builder(toBuilder = true, access = PACKAGE)
public record Withdrawal(
  UUID id,
  UUID publicId,
  @Nullable Long version,
  UUID exchangeId,
  String idempotencyReference,
  CryptoAmount amount,
  String address,
  Instant requestedAt,
  @Nullable Instant claimedUntil,
  @Nullable Instant sendAttemptedAt,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmount fee,
  @Nullable String failureReason,
  int failedChecks,
  @Nullable Instant settledAt,
  List<StatusHistory> statusHistory) implements StateProvider<Withdrawal.Status> {

  public enum Status {

    SEND_TRIGGERED, SEND_FAILED, CONFIRMATION_TRIGGERED, CONFIRMATION_COMPLETED, CONFIRMATION_FAILED, CONFIRMATION_PARKED;

    // The status shown outside venue-service; derived, never stored. A parked withdrawal waits for an
    // operator, who may still settle it either way.
    public ExternalStatus external() {
      return switch (this) {
        case SEND_TRIGGERED, CONFIRMATION_TRIGGERED, CONFIRMATION_PARKED -> ExternalStatus.PROCESSING;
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

    // Whether the withdrawal can change no more.
    public boolean isFinalState() {
      return finalState;
    }
  }

  // The length of the failure_reason and status history reason columns.
  public static final int MAX_REASON_LENGTH = 255;
  // How long after the first send a withdrawal the Venue does not list may be sent again. Every send
  // then falls well inside the history window the look-up asks, so a miss means the Venue has none.
  public static final Duration RESEND_HORIZON = Duration.ofDays(1);
  private static final String CUT = "...";

  static final StateMachine<Status, Withdrawal> STATE_MACHINE = StateMachine.<Status, Withdrawal>builder()
    .withExceptionProvider(WithdrawalStateMachineException::new)
    .withTransition(Status.SEND_TRIGGERED, Status.SEND_FAILED, WithdrawalSettled::of)
    .withTransition(Status.SEND_TRIGGERED, Status.CONFIRMATION_TRIGGERED, StateMachine.noAction())
    .withTransition(Status.CONFIRMATION_TRIGGERED, Status.CONFIRMATION_COMPLETED, WithdrawalSettled::of)
    .withTransition(Status.CONFIRMATION_TRIGGERED, Status.CONFIRMATION_FAILED, WithdrawalSettled::of)
    .withTransition(Status.CONFIRMATION_TRIGGERED, Status.CONFIRMATION_PARKED, StateMachine.noAction())
    .build();

  public Withdrawal {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(requestedAt, "requestedAt");
    statusHistory = List.copyOf(Objects.requireNonNull(statusHistory, "statusHistory"));
    if (statusHistory.isEmpty()) {
      throw new IllegalArgumentException("A withdrawal has at least one status");
    }
  }

  // Recorded and claimed by the delivery that records it. Ids are time-ordered, so the order of
  // internal ids is the order withdrawals were requested in.
  public static Withdrawal createNew(RequestWithdrawal request, Clock clock, Duration claim) {
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return Withdrawal.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .publicId(UuidCreator.getTimeOrderedEpoch())
      .version(null)
      .exchangeId(request.exchangeId())
      .idempotencyReference(request.idempotencyReference())
      .amount(request.amount())
      .address(request.address())
      .requestedAt(now)
      .claimedUntil(now.plus(claim))
      .failedChecks(0)
      .statusHistory(List.of(StatusHistory.newStatus(Status.SEND_TRIGGERED, clock, null)))
      .build();
  }

  // What the Venue is asked to send, under the withdrawal's withdrawOrderId.
  public WithdrawalOrder order() {
    return new WithdrawalOrder(publicId.toString(), amount, address);
  }

  // Whether the request asks for this same withdrawal. An amount equal in value is the same amount.
  public boolean matches(RequestWithdrawal request) {
    return exchangeId.equals(request.exchangeId()) && amount.asset() == request.amount().asset()
      && amount.value().compareTo(request.amount().value()) == 0 && address.equals(request.address());
  }

  // Whether the Venue has not yet accepted or refused it.
  public boolean isSending() {
    return getCurrentState() == Status.SEND_TRIGGERED;
  }

  // Whether the Venue accepted it and the poll waits for its confirmation.
  public boolean isAwaitingConfirmation() {
    return getCurrentState() == Status.CONFIRMATION_TRIGGERED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  // Whether an earlier delivery may have asked the Venue to send it.
  public boolean sendAttempted() {
    return sendAttemptedAt != null;
  }

  // Whether a withdrawal the Venue does not list may still be sent again at this moment.
  public boolean mayResendAt(Instant now) {
    return sendAttemptedAt == null || now.isBefore(sendAttemptedAt.plus(RESEND_HORIZON));
  }

  // Taken by a delivery that will ask the Venue about it, until now plus claim.
  public WithdrawalChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessSending();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  // Given up by a delivery that sent nothing, so the next one may take it at once.
  public WithdrawalChangeResult unclaim() {
    refuseUnlessSending();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  // Marked just before the Venue is asked to send it, and claimed again for the whole send. The
  // first attempt's time is kept, since the history window is anchored there.
  public WithdrawalChangeResult recordSendAttempt(Clock clock, Duration claim) {
    refuseUnlessSending();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    return withoutEvent(toBuilder()
      .sendAttemptedAt(sendAttemptedAt != null ? sendAttemptedAt : now)
      .claimedUntil(now.plus(claim))
      .build());
  }

  // The Venue did not take the first send: the next delivery's send is a first attempt again.
  public WithdrawalChangeResult forgetSendAttempt() {
    refuseUnlessSending();
    return withoutEvent(toBuilder().sendAttemptedAt(null).build());
  }

  // The Venue took the withdrawal under its own withdrawal ID; the confirmation poll takes it over.
  public WithdrawalChangeResult accept(String venueReference, Clock clock) {
    Objects.requireNonNull(venueReference, "venueReference");
    refuseUnlessSending();
    if (sendAttemptedAt == null) {
      throw WithdrawalRuleViolationException.noSendAttempted(this);
    }
    return toBuilder().venueWithdrawalReference(venueReference).claimedUntil(null).build()
      .changeState(Status.CONFIRMATION_TRIGGERED, clock, null);
  }

  // The Venue refused the first send, for the reason given, cut to MAX_REASON_LENGTH.
  public WithdrawalChangeResult failSend(String reason, Clock clock) {
    return settled(clock).failureReason(bounded(reason)).claimedUntil(null).build()
      .changeState(Status.SEND_FAILED, clock, bounded(reason));
  }

  // The Venue reports the withdrawal completed with the transaction hash and its fee. The fee is
  // rounded up to the Asset's decimals, never understating what was paid.
  public WithdrawalChangeResult complete(String hash, BigDecimal reportedFee, Clock clock) {
    Objects.requireNonNull(hash, "hash");
    if (reportedFee.signum() < 0) {
      throw new IllegalArgumentException("A withdrawal fee is not negative, got " + reportedFee.toPlainString());
    }
    return settled(clock).transactionHash(hash).fee(CryptoAmount.roundedUp(reportedFee, amount.asset())).build()
      .changeState(Status.CONFIRMATION_COMPLETED, clock, null);
  }

  // The Venue reports the withdrawal cancelled, rejected or failed, for the reason given.
  public WithdrawalChangeResult failConfirmation(String reason, Clock clock) {
    return settled(clock).failureReason(bounded(reason)).build()
      .changeState(Status.CONFIRMATION_FAILED, clock, bounded(reason));
  }

  // Counts a failure specific to this withdrawal. Below the limit only the count changes; at the
  // limit it is parked for an operator with the reason, and publishes nothing.
  public WithdrawalChangeResult recordFailedCheck(int maxFailedChecks, String reason, Clock clock) {
    STATE_MACHINE.getTransitionAction(this, Status.CONFIRMATION_PARKED);
    var counted = toBuilder().failedChecks(failedChecks + 1).build();
    if (counted.failedChecks() < maxFailedChecks) {
      return withoutEvent(counted);
    }
    return counted.changeState(Status.CONFIRMATION_PARKED, clock, bounded(reason));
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

  private WithdrawalBuilder settled(Clock clock) {
    return toBuilder().settledAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
  }

  private void refuseUnlessSending() {
    if (!isSending()) {
      throw WithdrawalRuleViolationException.notSending(this);
    }
  }

  private static WithdrawalChangeResult withoutEvent(Withdrawal withdrawal) {
    return new WithdrawalChangeResult(withdrawal, null);
  }

  private WithdrawalChangeResult changeState(Status next, Clock clock, @Nullable String reason) {
    var action = STATE_MACHINE.getTransitionAction(this, next);
    var history = new ArrayList<>(statusHistory);
    history.add(StatusHistory.newStatus(next, clock, reason));
    var changed = toBuilder().statusHistory(List.copyOf(history)).build();
    return new WithdrawalChangeResult(changed, action.apply(changed));
  }
}
