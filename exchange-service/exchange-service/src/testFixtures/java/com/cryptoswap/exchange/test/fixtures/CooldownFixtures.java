package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.expiredExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchangeWithoutRefundAddress;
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

@NoArgsConstructor(access = PRIVATE)
public final class CooldownFixtures {

  public static final AddressCooldown SOME_ADDRESS_COOLDOWN = new AddressCooldown(Duration.ofDays(7));
  public static final Instant SOME_COOLDOWN_START = SOME_LATE_DEPOSIT_DEADLINE.plus(Duration.ofMinutes(1));
  public static final Clock SOME_COOLDOWN_START_CLOCK = Clock.fixed(SOME_COOLDOWN_START, ZoneOffset.UTC);
  public static final Instant SOME_COOLDOWN_END = SOME_COOLDOWN_START.plus(Duration.ofDays(7));
  public static final Clock SOME_COOLDOWN_END_CLOCK = Clock.fixed(SOME_COOLDOWN_END, ZoneOffset.UTC);
  public static final String SOME_KEEPING_TRANSFER_ID = OTHER_TRANSFER_ID;

  public static Exchange finishedCoolingExchange() {
    return startCooldown(payoutPostedExchange());
  }

  public static Exchange refundedCoolingExchange() {
    return startCooldown(refundPostedExchange());
  }

  public static Exchange expiredCoolingExchange() {
    return startCooldown(expiredExchange());
  }

  public static Exchange expiredCoolingExchangeWithoutRefundAddress() {
    return startCooldown(expiredExchangeWithoutRefundAddress());
  }

  public static Exchange uniqueExpiredCoolingExchangeWithoutRefundAddress() {
    var created = Exchange.createNew(uniqueNewExchangeWithoutRefundAddress(), SOME_DEPOSIT_WINDOW, SOME_CLOCK)
      .exchange();
    return startCooldown(created.expire(SOME_EXPIRY_CLOCK).exchange());
  }

  public static Exchange releasedExchange() {
    return finishedCoolingExchange().releaseAddress(SOME_COOLDOWN_END_CLOCK).exchange();
  }

  public static Exchange addressKeptExchange() {
    return finishedCoolingExchange().holdAddress(SOME_KEEPING_TRANSFER_ID, SOME_COOLDOWN_START_CLOCK).exchange();
  }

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
