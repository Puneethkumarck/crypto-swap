package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalNotFoundException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRaceException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.withdrawal.model.WithdrawalChangeResult;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalClaim;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalLimits;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of a withdrawal. None calls the Venue: WithdrawalService and
// WithdrawalConfirmationService do, between them, with no transaction open. A step of the send is
// given the withdrawal as its delivery last saved it, so the save fails on its version when another
// delivery took it since. A withdrawal settles and its result is written to the outbox in one commit.
@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalCommandHandler {

  private final WithdrawalRepository repository;
  private final EventPublisher<StateChangedEvent> publisher;
  private final WithdrawalClaim claim;
  private final WithdrawalLimits limits;
  private final Clock clock;

  // The withdrawal, recorded and claimed by this delivery when it is new; claimed again while it is
  // being sent and no other delivery holds it; as it is once the Venue accepted or refused it. A
  // reference reused for another withdrawal is refused, and one claimed by another delivery throws a
  // retryable WithdrawalRaceException.
  @Transactional
  public Withdrawal record(RequestWithdrawal request) {
    var existing = repository.findByReference(request.idempotencyReference());
    if (existing.isEmpty()) {
      var created = repository.save(Withdrawal.createNew(request, clock, claim.duration()));
      log.info("Withdrawal requested withdrawalId={} reference={} exchangeId={} amount={} asset={} status={}",
        created.publicId(), created.idempotencyReference(), created.exchangeId(),
        created.amount().value().toPlainString(), created.amount().asset(), created.getCurrentState());
      return created;
    }
    var withdrawal = existing.get();
    if (!withdrawal.matches(request)) {
      log.error("Withdrawal reference reused for another withdrawal reference={} withdrawalId={}",
        request.idempotencyReference(), withdrawal.publicId());
      throw IdempotencyException.referenceUsedForAnotherWithdrawal(request.idempotencyReference());
    }
    if (!withdrawal.isSending()) {
      log.info("Withdrawal already sent withdrawalId={} reference={} status={}", withdrawal.publicId(),
        withdrawal.idempotencyReference(), withdrawal.getCurrentState());
      return withdrawal;
    }
    if (withdrawal.isClaimedAt(clock.instant())) {
      throw WithdrawalRaceException.inProgress(withdrawal.idempotencyReference());
    }
    log.info("Withdrawal being sent resumed withdrawalId={} reference={} sendAttempted={}", withdrawal.publicId(),
      withdrawal.idempotencyReference(), withdrawal.sendAttempted());
    return repository.save(withdrawal.claim(clock, claim.duration()).withdrawal());
  }

  // Commits, just before the Venue is asked to send the withdrawal, that it may be sent, and claims
  // it again for the whole send. From then on it is looked up before it is sent again.
  @Transactional
  public Withdrawal recordSendAttempt(Withdrawal held) {
    var attempted = repository.save(held.recordSendAttempt(clock, claim.duration()).withdrawal());
    log.info("Withdrawal send attempted withdrawalId={} reference={} sendAttemptedAt={} claimedUntil={}",
      attempted.publicId(), attempted.idempotencyReference(), attempted.sendAttemptedAt(), attempted.claimedUntil());
    return attempted;
  }

  // The Venue took the withdrawal; the confirmation poll goes on from here.
  @Transactional
  public void accept(Withdrawal held, String venueReference) {
    changeHeld(held, withdrawal -> withdrawal.accept(venueReference, clock));
  }

  // The Venue refused the first send; the failed result is published.
  @Transactional
  public void failSend(Withdrawal held, String reason) {
    changeHeld(held, withdrawal -> withdrawal.failSend(reason, clock));
  }

  // Lets the next delivery take the withdrawal at once, after a delivery that sent nothing. Only the
  // claim this delivery holds is given up: one another delivery took since is left alone. When the
  // Venue did not take this delivery's first send, the attempt is forgotten too, so the next
  // delivery's send is a first attempt.
  @Transactional
  public void unclaim(Withdrawal held, boolean forgetSendAttempt) {
    repository.findByPublicId(held.publicId())
      .filter(Withdrawal::isSending)
      .filter(current -> Objects.equals(current.claimedUntil(), held.claimedUntil()))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().withdrawal();
        repository.save(forgetSendAttempt ? unclaimed.forgetSendAttempt().withdrawal() : unclaimed);
      });
  }

  // The Venue reports the withdrawal completed; the completed result is published.
  @Transactional
  public void complete(UUID withdrawalId, String transactionHash, BigDecimal fee) {
    changeAwaitingConfirmation(withdrawalId, withdrawal -> withdrawal.complete(transactionHash, fee, clock));
  }

  // The Venue reports the withdrawal cancelled, rejected or failed; the failed result is published.
  @Transactional
  public void failConfirmation(UUID withdrawalId, String reason) {
    changeAwaitingConfirmation(withdrawalId, withdrawal -> withdrawal.failConfirmation(reason, clock));
  }

  // Counts an answer of the Venue about this withdrawal that cannot be used against it; at the limit
  // it is parked for an operator and publishes nothing.
  @Transactional
  public void recordFailedCheck(UUID withdrawalId, String detail) {
    var found = repository.findById(withdrawalId).filter(Withdrawal::isAwaitingConfirmation);
    if (found.isEmpty()) {
      return;
    }
    var result = found.get().recordFailedCheck(limits.maxFailedChecks(), detail, clock);
    var checked = repository.save(result.withdrawal());
    publisher.publish(result.event());
    if (checked.isAwaitingConfirmation()) {
      log.warn("Withdrawal confirmation check failed withdrawalId={} exchangeId={} failedChecks={} reason={}",
        checked.publicId(), checked.exchangeId(), checked.failedChecks(), detail);
    } else {
      log.error("Withdrawal parked for an operator, no longer polled withdrawalId={} exchangeId={} failedChecks={} "
        + "from={} to={} reason={}", checked.publicId(), checked.exchangeId(), checked.failedChecks(),
        Withdrawal.Status.CONFIRMATION_TRIGGERED, checked.getCurrentState(), detail);
    }
  }

  private void changeHeld(Withdrawal held, Function<Withdrawal, WithdrawalChangeResult> change) {
    var publicId = held.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> WithdrawalNotFoundException.of(publicId));
    if (!current.isSending()) {
      log.info("Withdrawal already sent withdrawalId={} status={}", publicId, current.getCurrentState());
      return;
    }
    save(held, change.apply(held));
  }

  private void changeAwaitingConfirmation(UUID withdrawalId, Function<Withdrawal, WithdrawalChangeResult> change) {
    repository.findById(withdrawalId).filter(Withdrawal::isAwaitingConfirmation)
      .ifPresent(withdrawal -> save(withdrawal, change.apply(withdrawal)));
  }

  private void save(Withdrawal before, WithdrawalChangeResult result) {
    var saved = repository.save(result.withdrawal());
    publisher.publish(result.event());
    var from = before.getCurrentState();
    var to = saved.getCurrentState();
    switch (to) {
      case CONFIRMATION_TRIGGERED -> log.info("Withdrawal accepted by the Venue withdrawalId={} reference={} "
        + "exchangeId={} venueWithdrawalReference={} from={} to={}", saved.publicId(), saved.idempotencyReference(),
        saved.exchangeId(), saved.venueWithdrawalReference(), from, to);
      case CONFIRMATION_COMPLETED -> log.info("Withdrawal completed withdrawalId={} reference={} exchangeId={} "
        + "transactionHash={} fee={} from={} to={}", saved.publicId(), saved.idempotencyReference(), saved.exchangeId(),
        saved.transactionHash(), Objects.requireNonNull(saved.fee()).value().toPlainString(), from, to);
      default -> log.warn("Withdrawal failed withdrawalId={} reference={} exchangeId={} reason={} from={} to={}",
        saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), saved.failureReason(), from, to);
    }
  }
}
