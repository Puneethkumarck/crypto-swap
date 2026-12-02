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

// Sends each withdrawal request to the Venue at most once, as far as our records and the Venue's
// history can tell (ADR-0002, ADR-0022). It records and claims the request first, then asks the
// Venue with no transaction open, then records the answer on the withdrawal as this delivery last
// saved it. Just before the Venue is asked to send, it commits that a send was attempted. The Venue
// does not say it refuses a repeated withdrawOrderId, so the last guard is a look-up: a delivery that
// finds an earlier attempt asks the Venue's history first, and sends again only when the history has
// none and the first attempt is recent enough for the history window to cover every send. A look-up
// that fails sends nothing.
//
// The claim: a delivery that sent nothing gives it up, so the next one may start at once. A delivery
// that asked the Venue to send keeps it until it ends, unless it recorded the Venue's answer or the
// Venue provably took nothing, so the next delivery's look-up comes only after the Venue's history
// has had that long to list the send (ADR-0022, Binance withdrawals). A refused first send publishes the failed result; a refused resend
// may be the Venue refusing the repeated withdrawOrderId, so it stays in flight.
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
          claim.done();
          return;
        }
        if (!recorded.mayResendAt(clock.instant())) {
          throw WithdrawalUnsettledException.of(order.withdrawOrderId(), TOO_LATE_TO_RESEND);
        }
        log.warn("Withdrawal not in the Venue's history after an attempt, sending again withdrawalId={} "
          + "sendAttemptedAt={}", recorded.publicId(), firstAttemptAt);
      }
      claim.update(commandHandler.recordSendAttempt(claim.withdrawal()));
      // From here the Venue may have the withdrawal, so the claim is kept unless the Venue provably
      // took nothing: whatever fails after the send, even our own save of its answer, leaves the
      // next delivery to look it up only once the claim ends.
      claim.sending();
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
          // A refused first send sent nothing: should recording the failure fail, the next delivery
          // sends again as a first attempt and is refused again.
          claim.nothingSent(true);
          commandHandler.failSend(claim.withdrawal(), refused.reason());
        }
      }
      claim.done();
    }
  }

  // The claim this delivery holds on a withdrawal, as it last saved it. Closed while held (an
  // exception left the withdrawal unsent), it gives the claim up. Closed while kept (a send whose
  // outcome is unknown), it leaves the claim to end on its own. A failure to give it up is added to
  // the exception in flight as a suppressed one, so it masks nothing; the claim then ends on its own.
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

    // The Venue is about to be asked to send: the claim is kept from now on.
    void sending() {
      state = State.KEPT;
    }

    // The Venue took nothing from this send; when it was the first attempt, the next delivery sends
    // without a look-up.
    void nothingSent(boolean firstAttempt) {
      state = State.HELD;
      forgetSendAttempt = firstAttempt;
    }

    // The answer is recorded, which clears the claim with it.
    void done() {
      state = State.DONE;
    }

    @Override
    public void close() {
      switch (state) {
        case DONE -> {
          // the recorded answer cleared the claim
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
