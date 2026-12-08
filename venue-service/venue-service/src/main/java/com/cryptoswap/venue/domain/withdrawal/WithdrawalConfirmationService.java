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

@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalConfirmationService {

  public enum CheckOutcome {
    CHECKED, VENUE_DOWN
  }

  private final WithdrawalRepository repository;
  private final VenueWithdrawals venue;
  private final WithdrawalCommandHandler commandHandler;
  private final WithdrawalLimits limits;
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
