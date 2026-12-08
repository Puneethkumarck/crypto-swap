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

@NoArgsConstructor(access = PRIVATE)
public final class ScreeningFixtures {

  public static final Instant SOME_SCREENING_TIME = SOME_DEPOSIT_TIME.plus(Duration.ofMinutes(10));
  public static final Clock SOME_SCREENING_CLOCK = Clock.fixed(SOME_SCREENING_TIME, ZoneOffset.UTC);
  public static final Duration SOME_SCREENING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_SCREENING_REFERENCE = screeningReference(SOME_EXCHANGE_ID);

  public static String screeningReference(UUID exchangeId) {
    return exchangeId + ":DEPOSIT_SCREENING_TRIGGERED";
  }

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

  public static final DepositScreeningRequest SOME_DEPOSIT_SCREENING_REQUEST = depositScreeningRequest(
    SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "0.5",
    com.cryptoswap.compliance.api.model.Asset.BTC);

  public static DepositScreeningDecision depositScreeningDecision(UUID exchangeId, Decision decision) {
    return decisionOn(depositScreeningRequestBuilder().exchangeId(exchangeId).reference(screeningReference(exchangeId))
      .build(), decision);
  }

  public static List<ExchangeChangeResult> screened(Exchange exchange, ScreeningDecision decision) {
    return new ExchangeStateUpdater().apply(exchange, exchange.screeningSteps(decision, SOME_SCREENING_CLOCK));
  }

  public static Exchange screeningExchange() {
    return postedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  public static Exchange uniqueScreeningExchange() {
    return uniquePostedExchange().requestScreening(SOME_SCREENING_CLOCK).exchange();
  }

  public static Exchange screeningFailedExchange() {
    return screeningExchange().failScreening(SOME_SCREENING_CLOCK).exchange();
  }

  public static Exchange screenedExchange() {
    return screened(screeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
  }

  public static Exchange heldExchange() {
    return screened(screeningExchange(), ScreeningDecision.HOLD).getLast().exchange();
  }
}
