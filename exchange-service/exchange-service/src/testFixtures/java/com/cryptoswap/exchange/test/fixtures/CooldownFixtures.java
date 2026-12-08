package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressCooldown;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

// The fixtures' Exchanges keeping their Deposit Address through a 7-day cooldown (#33). It starts a minute after the
// fixtures' late-deposit window ends, so an Expired Exchange may start it too, and a transfer other than the deposit,
// OTHER_TRANSFER_ID, can keep the address. Each Exchange walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class CooldownFixtures {

  public static final AddressCooldown SOME_ADDRESS_COOLDOWN = new AddressCooldown(Duration.ofDays(7));
  public static final Instant SOME_COOLDOWN_START = SOME_LATE_DEPOSIT_DEADLINE.plus(Duration.ofMinutes(1));
  public static final Clock SOME_COOLDOWN_START_CLOCK = Clock.fixed(SOME_COOLDOWN_START, ZoneOffset.UTC);
  public static final Instant SOME_COOLDOWN_END = SOME_COOLDOWN_START.plus(Duration.ofDays(7));
  public static final Clock SOME_COOLDOWN_END_CLOCK = Clock.fixed(SOME_COOLDOWN_END, ZoneOffset.UTC);
  public static final String SOME_KEEPING_TRANSFER_ID = OTHER_TRANSFER_ID;

  // The fixtures' Finished Exchange, its payout Posting recorded, in its cooldown.
  public static Exchange finishedCoolingExchange() {
    return startCooldown(payoutPostedExchange());
  }

  // The fixtures' Refunded Exchange, its refund Posting recorded, in its cooldown.
  public static Exchange refundedCoolingExchange() {
    return startCooldown(refundPostedExchange());
  }

  // The fixtures' Expired Exchange, its late-deposit window ended, in its cooldown.
  public static Exchange expiredCoolingExchange() {
    return startCooldown(expiredExchange());
  }

  // The fixtures' Finished Exchange whose cooldown ended and whose release was requested.
  public static Exchange releasedExchange() {
    return finishedCoolingExchange().releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
  }

  // The fixtures' Finished Exchange whose address another transfer keeps, seen as the cooldown started.
  public static Exchange addressKeptExchange() {
    return finishedCoolingExchange().holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK).exchange();
  }

  // An Exchange of its own, for tests that share a database: Finished, its payout Posting recorded, with a cooldown
  // that started a year before the fixtures' times, so it has ended by any real clock and its address can be released.
  public static Exchange uniqueCooledExchange() {
    var updater = new ExchangeStateUpdater();
    var paidOut = paidOut(uniquePayingOutExchange(), COMPLETED_PAYOUT).getLast().exchange();
    var posting = paidOut.requestPayoutPosting(SOME_SWEEP_CLOCK).exchange();
    var posted = updater.apply(posting, posting.payoutPostingSteps(PostingOutcome.POSTED, SOME_SWEEP_CLOCK)).getLast()
      .exchange();
    var aYearBefore = Clock.offset(SOME_SWEEP_CLOCK, Duration.ofDays(-365));
    return posted.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, aYearBefore).exchange();
  }

  private static Exchange startCooldown(Exchange finished) {
    return finished.startCooldown(SOME_ADDRESS_COOLDOWN, SOME_LATE_DEPOSIT_WINDOW, SOME_COOLDOWN_START_CLOCK)
      .exchange();
  }
}
