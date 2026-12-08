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

@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalCommandHandler {

  private final WithdrawalRepository repository;
  private final EventPublisher<StateChangedEvent> publisher;
  private final WithdrawalClaim claim;
  private final WithdrawalLimits limits;
  private final Clock clock;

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

  @Transactional
  public Withdrawal recordSendAttempt(Withdrawal held) {
    var attempted = repository.save(held.recordSendAttempt(clock, claim.duration()).withdrawal());
    log.info("Withdrawal send attempted withdrawalId={} reference={} sendAttemptedAt={} claimedUntil={}",
      attempted.publicId(), attempted.idempotencyReference(), attempted.sendAttemptedAt(), attempted.claimedUntil());
    return attempted;
  }

  @Transactional
  public void accept(Withdrawal held, String venueReference) {
    changeHeld(held, withdrawal -> withdrawal.accept(venueReference, clock));
  }

  @Transactional
  public void failSend(Withdrawal held, String reason) {
    changeHeld(held, withdrawal -> withdrawal.failSend(reason, clock));
  }

  @Transactional
  public void unclaim(Withdrawal held, boolean forgetSendAttempt) {
    repository.findByPublicId(held.publicId())
      .filter(Withdrawal::isSending)
      .filter(current -> stillUnderTheClaimOf(current, held))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().withdrawal();
        repository.save(forgetSendAttempt ? unclaimed.forgetSendAttempt().withdrawal() : unclaimed);
      });
  }

  @Transactional
  public void complete(UUID withdrawalId, String transactionHash, BigDecimal fee) {
    changeAwaitingConfirmation(withdrawalId, withdrawal -> withdrawal.complete(transactionHash, fee, clock));
  }

  @Transactional
  public void failConfirmation(UUID withdrawalId, String reason) {
    changeAwaitingConfirmation(withdrawalId, withdrawal -> withdrawal.failConfirmation(reason, clock));
  }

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

  private static boolean stillUnderTheClaimOf(Withdrawal current, Withdrawal held) {
    return Objects.equals(current.claimedUntil(), held.claimedUntil());
  }

  private void changeHeld(Withdrawal asThisDeliveryLastSavedIt, Function<Withdrawal, WithdrawalChangeResult> change) {
    var publicId = asThisDeliveryLastSavedIt.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> WithdrawalNotFoundException.of(publicId));
    if (!current.isSending()) {
      log.info("Withdrawal already sent withdrawalId={} status={}", publicId, current.getCurrentState());
      return;
    }
    save(asThisDeliveryLastSavedIt, change.apply(asThisDeliveryLastSavedIt));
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
