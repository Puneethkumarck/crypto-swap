package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

// The fixtures' Exchange through the screening of its confirmed deposit, ten minutes after the deposit: requested,
// decided, timed out and held. Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class ScreeningFixtures {

  public static final Instant SOME_SCREENING_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(10));
  public static final Clock SOME_SCREENING_CLOCK = Clock.fixed(SOME_SCREENING_TIME, ZoneOffset.UTC);
  public static final Duration SOME_SCREENING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_SCREENING_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_SCREENING_TRIGGERED";
  public static final String SOME_POSTING_REFERENCE = SOME_EXCHANGE_ID + ":DEPOSIT_CONFIRMED";

  // Every change a decision makes to the Exchange at the fixtures' screening time, as the handler applies them.
  public static List<ExchangeChangeResult> screened(Exchange exchange, ScreeningDecision decision) {
    return new ExchangeStateUpdater().apply(exchange, exchange.screeningSteps(decision, SOME_SCREENING_CLOCK));
  }

  // The fixtures' Exchange once its confirmed deposit's screening is requested.
  public static Exchange screeningExchange() {
    return confirmedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // The fixtures' Exchange once no screening decision came in time.
  public static Exchange screeningFailedExchange() {
    return screeningExchange().failScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // The fixtures' Exchange once screening decided proceed.
  public static Exchange screenedExchange() {
    return screened(screeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
  }

  // The fixtures' Exchange once screening held its deposit, in Verifying.
  public static Exchange heldExchange() {
    return screened(screeningExchange(), ScreeningDecision.HOLD).getLast().exchange();
  }
}
