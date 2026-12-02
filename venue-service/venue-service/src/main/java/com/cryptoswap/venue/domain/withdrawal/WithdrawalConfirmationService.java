package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalLimits;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Asks the Venue's history about withdrawals it accepted, with no transaction open, and hands each
// answer to the command handler (ADR-0021). A pending answer counts nothing, and a withdrawal has no
// deadline. A Venue that cannot answer, limits us or refuses our configuration fails every withdrawal
// alike, so it counts against none, and the poll stops until its next run.
@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalConfirmationService {

  // What a check found out: the Venue answered about the withdrawal, or the Venue answers nobody now.
  public enum CheckOutcome {
    CHECKED, VENUE_DOWN
  }

  private final WithdrawalRepository repository;
  private final VenueWithdrawals venue;
  private final WithdrawalCommandHandler commandHandler;
  private final WithdrawalLimits limits;
  // The last withdrawal the Venue answered about. Each poll goes on after it and starts again from
  // the oldest once none is left, so every withdrawal is asked about in turn, however many stay
  // pending, and a poll the Venue stops goes on from the withdrawal it could not ask about. The poll
  // runs on one replica at a time; another replica starts from the oldest.
  private final AtomicReference<@Nullable UUID> cursor = new AtomicReference<>();

  public List<UUID> openWithdrawals() {
    var after = cursor.get();
    var page = repository.findAwaitingConfirmationAfter(after, limits.withdrawalsPerPoll());
    if (page.isEmpty() && after != null) {
      cursor.set(null);
      return repository.findAwaitingConfirmationAfter(null, limits.withdrawalsPerPoll());
    }
    return page;
  }

  public CheckOutcome check(UUID withdrawalId) {
    var found = repository.findById(withdrawalId).filter(Withdrawal::isAwaitingConfirmation);
    if (found.isEmpty()) {
      cursor.set(withdrawalId);
      return CheckOutcome.CHECKED;
    }
    var withdrawal = found.get();
    VenueWithdrawalStatus status;
    try {
      status = venue.status(withdrawal.order(), Objects.requireNonNull(withdrawal.sendAttemptedAt(), "sent"));
    } catch (VenueUnavailableException e) {
      log.warn("Withdrawals not checked, the Venue is unavailable withdrawalId={} reason={}", withdrawal.publicId(),
        e.getMessage());
      return CheckOutcome.VENUE_DOWN;
    } catch (VenueRefusedException e) {
      log.error("Withdrawals not checked, the Venue refused our request withdrawalId={}", withdrawal.publicId(), e);
      return CheckOutcome.VENUE_DOWN;
    }
    // The Venue answered about this withdrawal: the next poll goes on after it, even if handling the
    // answer fails, so a withdrawal whose handling keeps failing cannot hold the head of the queue.
    cursor.set(withdrawalId);
    switch (status) {
      case VenueWithdrawalStatus.Pending() -> log.debug("Withdrawal not yet confirmed withdrawalId={} exchangeId={}",
        withdrawal.publicId(), withdrawal.exchangeId());
      case VenueWithdrawalStatus.Completed(var hash, var fee) -> commandHandler.complete(withdrawalId, hash, fee);
      case VenueWithdrawalStatus.Failed(var reason) -> commandHandler.failConfirmation(withdrawalId, reason);
      case VenueWithdrawalStatus.Unusable(var reason) -> commandHandler.recordFailedCheck(withdrawalId, reason);
    }
    return CheckOutcome.CHECKED;
  }
}
