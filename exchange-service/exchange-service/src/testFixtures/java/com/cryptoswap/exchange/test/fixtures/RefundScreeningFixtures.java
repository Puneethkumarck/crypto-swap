package com.cryptoswap.exchange.test.fixtures;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.FAILED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.FAILED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.AddressScreeningFixtures;
import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class RefundScreeningFixtures {

  public static final Instant SOME_REFUND_SCREENING_TIME = SOME_REFUND_TIME;
  public static final Clock SOME_REFUND_SCREENING_CLOCK = Clock.fixed(SOME_REFUND_SCREENING_TIME, ZoneOffset.UTC);
  public static final Instant SOME_REFUND_SCREENING_DECISION_TIME = SOME_REFUND_SCREENING_TIME
    .plus(Duration.ofMinutes(1));
  public static final Clock SOME_REFUND_SCREENING_DECISION_CLOCK = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME,
    ZoneOffset.UTC);
  public static final Duration SOME_REFUND_SCREENING_TIMEOUT = Duration.ofMinutes(30);
  public static final String SOME_REFUND_SCREENING_REFERENCE = refundScreeningReference(SOME_EXCHANGE_ID, 1);
  public static final String SECOND_REFUND_SCREENING_REFERENCE = refundScreeningReference(SOME_EXCHANGE_ID, 2);

  public static String refundScreeningReference(UUID exchangeId, int number) {
    return exchangeId + ":REFUND_SCREENING_TRIGGERED:" + number;
  }

  public static AddressScreeningRequest addressScreeningRequest(UUID exchangeId, String reference, Asset asset,
    String address) {
    return AddressScreeningFixtures.addressScreeningRequestBuilder().exchangeId(exchangeId).reference(reference)
      .asset(com.cryptoswap.compliance.api.model.Asset.valueOf(asset.name())).address(address).build();
  }

  public static AddressScreeningDecision addressScreeningDecision(UUID exchangeId, Decision decision) {
    return new AddressScreeningDecision(exchangeId, refundScreeningReference(exchangeId, 1), decision);
  }

  public static List<ExchangeChangeResult> refundScreeningEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.refundScreeningSteps(SOME_REFUND_REASON,
      SOME_REFUND_SCREENING_CLOCK));
  }

  public static List<ExchangeChangeResult> refundScreeningDecided(Exchange exchange, ScreeningDecision decision) {
    var reference = Objects.requireNonNull(exchange.refundScreening(), "a refund screening").reference();
    return new ExchangeStateUpdater().apply(exchange, exchange.refundScreeningDecisionSteps(reference, decision,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_SCREENING_DECISION_CLOCK));
  }

  public static Exchange refundScreeningExchange() {
    return refundScreeningEntered(screenedExchange()).getLast().exchange();
  }

  public static Exchange uniqueRefundScreeningExchange() {
    var screened = ScreeningFixtures.screened(ScreeningFixtures.uniqueScreeningExchange(), ScreeningDecision.PROCEED)
      .getLast().exchange();
    return refundScreeningEntered(screened).getLast().exchange();
  }

  public static Exchange uniqueRefundScreeningStoppedExchange() {
    return refundScreeningDecided(uniqueRefundScreeningExchange(), ScreeningDecision.REFUSE).getLast().exchange();
  }

  public static Exchange refundScreeningCompletedExchange() {
    var screening = refundScreeningExchange();
    var reference = Objects.requireNonNull(screening.refundScreening()).reference();
    return screening.refundScreeningDecisionSteps(reference, ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_SCREENING_DECISION_CLOCK).getFirst().apply(screening).exchange();
  }

  public static Exchange refundScreeningStoppedExchange() {
    return refundScreeningDecided(refundScreeningExchange(), ScreeningDecision.REFUSE).getLast().exchange();
  }

  public static Exchange refundScreeningTimedOutExchange() {
    var screening = refundScreeningExchange();
    var reference = Objects.requireNonNull(screening.refundScreening()).reference();
    return new ExchangeStateUpdater().apply(screening, screening.refundScreeningTimeoutSteps(reference,
      SOME_REFUND_SCREENING_DECISION_CLOCK)).getLast().exchange();
  }

  public static Exchange screenedRefundingExchange() {
    return refundScreeningDecided(refundScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
  }

  public static Exchange screenedRefundFailedExchange() {
    return refunded(screenedRefundingExchange(), FAILED_REFUND).getLast().exchange();
  }

  public static Exchange retriedAt(Exchange exchange, Clock clock) {
    var ordered = exchange.orderRecovery(new RecoveryOrder("retry-" + exchange.stageHistory().size(),
      RecoveryAction.RETRY, "Screened again"), clock).exchange();
    return new ExchangeStateUpdater().apply(ordered, ordered.retrySteps(SOME_MARGIN, clock)).getLast().exchange();
  }

  public static List<ExchangeChangeResult> returnScreeningEntered(Exchange exchange) {
    return new ExchangeStateUpdater().apply(exchange, exchange.venueReturnScreeningSteps(
      SOME_REFUND_SCREENING_CLOCK));
  }

  public static Exchange returnScreeningExchange() {
    return returnScreeningEntered(returnOrderedExchange()).getLast().exchange();
  }

  public static Exchange heldAddressReturnScreeningExchange() {
    var held = returnAddressHeldExchange();
    var ordered = held.orderRecovery(new RecoveryOrder("return-held", RecoveryAction.RETURN, "Return it"),
      SOME_REFUND_SCREENING_CLOCK).exchange();
    return returnScreeningEntered(ordered).getLast().exchange();
  }

  public static Exchange returnScreeningStoppedExchange() {
    return refundScreeningDecided(returnScreeningExchange(), ScreeningDecision.REFUSE).getLast().exchange();
  }

  public static Exchange screenedReturningExchange() {
    return refundScreeningDecided(returnScreeningExchange(), ScreeningDecision.PROCEED).getLast().exchange();
  }

  public static Exchange screenedReturnFailedExchange() {
    var returning = screenedReturningExchange();
    return new ExchangeStateUpdater().apply(returning, returning.venueReturnResultSteps(FAILED_RETURN,
      SOME_REFUND_SCREENING_DECISION_CLOCK)).getLast().exchange();
  }

  public static Exchange screenedReturnTimedOutExchange() {
    return screenedReturningExchange().failVenueReturn(SOME_REFUND_SCREENING_DECISION_CLOCK).exchange();
  }
}
