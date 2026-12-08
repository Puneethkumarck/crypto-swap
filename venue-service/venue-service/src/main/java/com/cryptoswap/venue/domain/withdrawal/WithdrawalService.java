package com.cryptoswap.venue.domain.withdrawal;

import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.exceptions.SendNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalUnsettledException;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class WithdrawalService implements EventHandler<RequestWithdrawal> {

  static final String TOO_LATE_TO_RESEND = "the Venue lists no withdrawal under its withdrawOrderId, and the first "
    + "attempt is too old for the history to show every send";
  static final String RESEND_REFUSED = "the Venue refused a resend, which may be its refusal of the repeated "
    + "withdrawOrderId: %s";

  private final WithdrawalCommandHandler commandHandler;
  private final VenueWithdrawals venue;
  private final Clock clock;

  @Override
  public void handle(RequestWithdrawal request) {
    var recorded = commandHandler.record(request);
    if (!recorded.isSending()) {
      return;
    }
    var order = recorded.order();
    var firstAttemptAt = recorded.sendAttemptedAt();
    try (var claim = new HeldClaim(recorded)) {
      if (firstAttemptAt != null) {
        Optional<String> earlier;
        try {
          earlier = venue.find(order, firstAttemptAt);
        } catch (VenueUnavailableException | VenueRefusedException e) {
          throw WithdrawalUnsettledException.of(order.withdrawOrderId(), e);
        }
        if (earlier.isPresent()) {
          log.info("Withdrawal found in the Venue's history withdrawalId={}", recorded.publicId());
          commandHandler.accept(claim.withdrawal(), earlier.get());
          claim.answerRecorded();
          return;
        }
        if (!recorded.mayResendAt(clock.instant())) {
          throw WithdrawalUnsettledException.of(order.withdrawOrderId(), TOO_LATE_TO_RESEND);
        }
        log.warn("Withdrawal not in the Venue's history after an attempt, sending again withdrawalId={} "
          + "sendAttemptedAt={}", recorded.publicId(), firstAttemptAt);
      }
      claim.update(commandHandler.recordSendAttempt(claim.withdrawal()));
      claim.keepWhileTheVenueIsAsked();
      VenueWithdrawalSend answer;
      try {
        answer = venue.send(order);
      } catch (SendNotTakenException e) {
        claim.nothingSent(firstAttemptAt == null);
        throw e;
      } catch (VenueUnavailableException | VenueRefusedException e) {
        throw WithdrawalUnsettledException.of(order.withdrawOrderId(), e);
      }
      switch (answer) {
        case VenueWithdrawalSend.Accepted accepted -> commandHandler.accept(claim.withdrawal(),
          accepted.venueWithdrawalReference());
        case VenueWithdrawalSend.Refused refused -> {
          if (firstAttemptAt != null) {
            throw WithdrawalUnsettledException.of(order.withdrawOrderId(), RESEND_REFUSED.formatted(refused.reason()));
          }
          claim.nothingSent(true);
          commandHandler.failSend(claim.withdrawal(), refused.reason());
        }
      }
      claim.answerRecorded();
    }
  }

  private final class HeldClaim implements AutoCloseable {

    private enum State {
      HELD, KEPT, DONE
    }

    private Withdrawal withdrawal;
    private State state = State.HELD;
    private boolean forgetSendAttempt;

    private HeldClaim(Withdrawal withdrawal) {
      this.withdrawal = withdrawal;
    }

    Withdrawal withdrawal() {
      return withdrawal;
    }

    void update(Withdrawal saved) {
      withdrawal = saved;
    }

    void keepWhileTheVenueIsAsked() {
      state = State.KEPT;
    }

    void nothingSent(boolean firstAttempt) {
      state = State.HELD;
      forgetSendAttempt = firstAttempt;
    }

    void answerRecorded() {
      state = State.DONE;
    }

    @Override
    public void close() {
      switch (state) {
        case DONE -> {
        }
        case KEPT -> log.warn("Withdrawal send outcome unknown, claim kept withdrawalId={} reference={} "
          + "claimedUntil={}", withdrawal.publicId(), withdrawal.idempotencyReference(), withdrawal.claimedUntil());
        case HELD -> {
          log.warn("Withdrawal left unsent, to be tried again withdrawalId={} reference={} sendAttempted={}",
            withdrawal.publicId(), withdrawal.idempotencyReference(),
            !forgetSendAttempt && withdrawal.sendAttempted());
          commandHandler.unclaim(withdrawal, forgetSendAttempt);
        }
      }
    }
  }
}
