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

    public boolean isFinalState() {
      return finalState;
    }
  }

  public static final int MAX_REASON_LENGTH = 255;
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

  public WithdrawalOrder order() {
    return new WithdrawalOrder(publicId.toString(), amount, address);
  }

  public boolean matches(RequestWithdrawal request) {
    return exchangeId.equals(request.exchangeId()) && amount.asset() == request.amount().asset()
      && amount.value().compareTo(request.amount().value()) == 0 && address.equals(request.address());
  }

  public boolean isSending() {
    return getCurrentState() == Status.SEND_TRIGGERED;
  }

  public boolean isAwaitingConfirmation() {
    return getCurrentState() == Status.CONFIRMATION_TRIGGERED;
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  public boolean sendAttempted() {
    return sendAttemptedAt != null;
  }

  public boolean mayResendAt(Instant now) {
    return sendAttemptedAt == null || now.isBefore(sendAttemptedAt.plus(RESEND_HORIZON));
  }

  public WithdrawalChangeResult claim(Clock clock, Duration claim) {
    refuseUnlessSending();
    return withoutEvent(toBuilder().claimedUntil(clock.instant().truncatedTo(ChronoUnit.MICROS).plus(claim)).build());
  }

  public WithdrawalChangeResult unclaim() {
    refuseUnlessSending();
    return withoutEvent(toBuilder().claimedUntil(null).build());
  }

  public WithdrawalChangeResult recordSendAttempt(Clock clock, Duration claim) {
    refuseUnlessSending();
    var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var firstAttemptAt = sendAttemptedAt != null ? sendAttemptedAt : now;
    return withoutEvent(toBuilder()
      .sendAttemptedAt(firstAttemptAt)
      .claimedUntil(now.plus(claim))
      .build());
  }

  public WithdrawalChangeResult forgetSendAttempt() {
    refuseUnlessSending();
    return withoutEvent(toBuilder().sendAttemptedAt(null).build());
  }

  public WithdrawalChangeResult accept(String venueReference, Clock clock) {
    Objects.requireNonNull(venueReference, "venueReference");
    refuseUnlessSending();
    if (sendAttemptedAt == null) {
      throw WithdrawalRuleViolationException.noSendAttempted(this);
    }
    return toBuilder().venueWithdrawalReference(venueReference).claimedUntil(null).build()
      .changeState(Status.CONFIRMATION_TRIGGERED, clock, null);
  }

  public WithdrawalChangeResult failSend(String reason, Clock clock) {
    return settled(clock).failureReason(bounded(reason)).claimedUntil(null).build()
      .changeState(Status.SEND_FAILED, clock, bounded(reason));
  }

  public WithdrawalChangeResult complete(String hash, BigDecimal reportedFee, Clock clock) {
    Objects.requireNonNull(hash, "hash");
    if (reportedFee.signum() < 0) {
      throw new IllegalArgumentException("A withdrawal fee is not negative, got " + reportedFee.toPlainString());
    }
    return settled(clock).transactionHash(hash).fee(CryptoAmount.roundedUp(reportedFee, amount.asset())).build()
      .changeState(Status.CONFIRMATION_COMPLETED, clock, null);
  }

  public WithdrawalChangeResult failConfirmation(String reason, Clock clock) {
    return settled(clock).failureReason(bounded(reason)).build()
      .changeState(Status.CONFIRMATION_FAILED, clock, bounded(reason));
  }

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
