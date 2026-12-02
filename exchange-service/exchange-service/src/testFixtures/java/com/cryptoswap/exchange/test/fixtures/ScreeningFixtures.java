package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.decisionOn;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.depositScreeningRequestBuilder;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_TIME;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.uniquePostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

// The fixtures' Exchange through the screening of its recorded deposit, ten minutes after the deposit: requested,
// decided, timed out and held. Each walks the real state machine, as ExchangeCommandHandler does.
@NoArgsConstructor(access = PRIVATE)
public final class ScreeningFixtures {

  public static final Instant SOME_SCREENING_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(10));
  public static final Clock SOME_SCREENING_CLOCK = Clock.fixed(SOME_SCREENING_TIME, ZoneOffset.UTC);
  public static final Duration SOME_SCREENING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_SCREENING_REFERENCE = screeningReference(SOME_EXCHANGE_ID);

  // The reference of an Exchange's deposit screening request: the Exchange ID and the Stage that publishes it.
  public static String screeningReference(UUID exchangeId) {
    return exchangeId + ":DEPOSIT_SCREENING_TRIGGERED";
  }

  // The deposit screening request compliance-service receives for an Exchange's recorded deposit.
  public static DepositScreeningRequest depositScreeningRequest(UUID exchangeId, String depositAddress,
    String transactionHash, String amount, com.cryptoswap.compliance.api.model.Asset asset) {
    return depositScreeningRequestBuilder()
      .exchangeId(exchangeId)
      .reference(screeningReference(exchangeId))
      .asset(asset)
      .depositAddress(depositAddress)
      .transactionHash(transactionHash)
      .amount(new BigDecimal(amount))
      .build();
  }

  // The deposit screening request for the fixtures' Exchange and its 0.5 BTC deposit.
  public static final DepositScreeningRequest SOME_DEPOSIT_SCREENING_REQUEST = depositScreeningRequest(
    SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "0.5",
    com.cryptoswap.compliance.api.model.Asset.BTC);

  // compliance-service's decision on an Exchange's deposit screening request, under that request's reference.
  public static DepositScreeningDecision depositScreeningDecision(UUID exchangeId, Decision decision) {
    return decisionOn(depositScreeningRequestBuilder().exchangeId(exchangeId).reference(screeningReference(exchangeId))
      .build(), decision);
  }

  // Every change a decision makes to the Exchange at the fixtures' screening time, as the handler applies them.
  public static List<ExchangeChangeResult> screened(Exchange exchange, ScreeningDecision decision) {
    return new ExchangeStateUpdater().apply(exchange, exchange.screeningSteps(decision, SOME_SCREENING_CLOCK));
  }

  // The fixtures' Exchange once its recorded deposit's screening is requested.
  public static Exchange screeningExchange() {
    return postedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  // An Exchange of its own, for tests that share a database, once its recorded 0.5 BTC deposit's screening is
  // requested.
  public static Exchange uniqueScreeningExchange() {
    return uniquePostedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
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
