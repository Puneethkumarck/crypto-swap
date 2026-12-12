package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.FAILED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_HELD_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnOrderedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SECOND_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.heldAddressReturnScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningDecided;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.retriedAt;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningEntered;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedReturnFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedReturnTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ExchangeVenueReturnScreeningTest {

  private static final Clock LATER = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME.plusSeconds(60),
    ZoneOffset.UTC);

  @Test
  void shouldScreenTheAddressOnFileBeforeAnOrderedReturn() {
    // given
    var ordered = returnOrderedExchange();
    var entered = withStagesAt(SOME_REFUND_SCREENING_TIME, ordered.toBuilder()
      .refundReason(RefundReason.EXCHANGE_FAILED).build(), Exchange.Stage.REFUND_SCREENING_TRIGGERED);
    var recorded = entered.toBuilder().refundScreening(RefundScreening.requested(1, SOME_REFUND_SCREENING_REFERENCE,
      SOME_REFUND_ADDRESS)).build();
    var expected = List.of(
      new ExchangeChangeResult(entered, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.REFUND_PENDING,
        SOME_REFUND_SCREENING_TIME)),
      new ExchangeChangeResult(recorded, new AddressScreeningRequested(SOME_EXCHANGE_ID,
        SOME_REFUND_SCREENING_REFERENCE, Asset.BTC, SOME_REFUND_ADDRESS)));

    // when
    var actual = returnScreeningEntered(ordered);

    // then
    assertThat(actual.subList(0, 2)).usingRecursiveComparison().isEqualTo(expected);
    assertThat(actual.getLast().exchange()).extracting(Exchange::venueReturn, Exchange::awaitsReturnOrder)
      .containsExactly(null, false);
  }

  @Test
  void shouldScreenAHeldAddressOnceAReturnOrderReleasesIt() {
    // when
    var actual = heldAddressReturnScreeningExchange();

    // then
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundAddress, Exchange::refundScreening,
      Exchange::venueReturn)
      .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED, SOME_HELD_REFUND_ADDRESS,
        RefundScreening.requested(1, SOME_REFUND_SCREENING_REFERENCE, SOME_HELD_REFUND_ADDRESS), null);
  }

  @Test
  void shouldScreenAnAddressGivenForAWaitingReturn() {
    // given
    var given = returnAddressMissingExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

    // when
    var actual = returnScreeningEntered(given).getLast().exchange();

    // then
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening)
      .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        RefundScreening.requested(1, SOME_REFUND_SCREENING_REFERENCE, OTHER_REFUND_ADDRESS));
  }

  @Test
  void shouldScreenNothingForAReturnWithNoAddress() {
    // when
    var actual = returnAddressMissingExchange().venueReturnScreeningSteps(LATER);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldScreenNothingAgainWhileTheReturnsScreeningIsInFlight() {
    // when
    var actual = returnScreeningExchange().venueReturnScreeningSteps(LATER);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldGoThroughCompletedToTheReturnOnAProceed() {
    // given
    var screening = returnScreeningExchange();
    var proceeded = withStagesAt(SOME_REFUND_SCREENING_DECISION_TIME, screening.toBuilder()
      .refundScreening(Objects.requireNonNull(screening.refundScreening()).decided(ScreeningDecision.PROCEED))
      .build(), Exchange.Stage.REFUND_SCREENING_COMPLETED);
    var returning = withStagesAt(SOME_REFUND_SCREENING_DECISION_TIME, proceeded,
      Exchange.Stage.VENUE_RETURN_TRIGGERED);
    var reference = venueReturnReference(SOME_EXCHANGE_ID);
    var expected = List.of(
      new ExchangeChangeResult(proceeded, null),
      new ExchangeChangeResult(returning, new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.FAILED,
        SOME_REFUND_SCREENING_DECISION_TIME)),
      new ExchangeChangeResult(returning.toBuilder().venueReturn(VenueReturnTransfer.requested(reference, 1,
        SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS)).build(),
        new VenueReturnRequested(SOME_EXCHANGE_ID, reference, SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS)));

    // when
    var actual = refundScreeningDecided(screening, ScreeningDecision.PROCEED);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldStopForAnOperatorWithNothingWithdrawnOnAnyOtherDecision(ScreeningDecision decision) {
    // when
    var actual = refundScreeningDecided(returnScreeningExchange(), decision).getLast().exchange();

    // then
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::venueReturn, Exchange::isDelayed,
      Exchange::retryOffered)
      .containsExactly(Exchange.Stage.REFUND_SCREENING_FAILED, null, true, true);
  }

  @Test
  void shouldScreenAnOperatorsAddressForTheReturnUnderTheNextNumber() {
    // given
    var given = returnScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();

    // when
    var actual = returnScreeningEntered(given).getLast().exchange();

    // then
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening)
      .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        RefundScreening.requested(2, SECOND_REFUND_SCREENING_REFERENCE, OTHER_REFUND_ADDRESS));
  }

  @Test
  void shouldScreenNothingAgainForTheAddressThatWasRefused() {
    // when
    var actual = returnScreeningStoppedExchange().venueReturnScreeningSteps(LATER);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldReturnToTheOperatorsAddressOnceItIsScreened() {
    // given
    var given = returnScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    var rescreened = returnScreeningEntered(given).getLast().exchange();

    // when
    var actual = refundScreeningDecided(rescreened, ScreeningDecision.PROCEED).getLast();

    // then
    assertThat(actual.event()).isEqualTo(new VenueReturnRequested(SOME_EXCHANGE_ID,
      venueReturnReference(SOME_EXCHANGE_ID), SOME_SWEPT_AMOUNT, OTHER_REFUND_ADDRESS));
  }

  @Test
  void shouldApplyNoProceedForAnEarlierReference() {
    // given
    var given = returnScreeningStoppedExchange().setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    var second = returnScreeningEntered(given).getLast().exchange();

    // when
    var actual = second.refundScreeningDecisionSteps(SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED,
      null, LATER);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldScreenAFailedReturnAgainBeforeItsRetry() {
    // given
    var failed = screenedReturnFailedExchange();

    // when
    var actual = retriedAt(failed, LATER);

    // then
    assertThat(failed.restartsOnRetry()).isTrue();
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening, Exchange::awaitsRetry)
      .containsExactly(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
        RefundScreening.requested(2, SECOND_REFUND_SCREENING_REFERENCE, SOME_REFUND_ADDRESS), false);
  }

  @Test
  void shouldSendAFailedReturnAgainToTheAddressOnFileUnderTheNextAttemptOnceScreened() {
    // given
    var refused = refundScreeningDecided(retriedAt(screenedReturnFailedExchange(), LATER), ScreeningDecision.REFUSE)
      .getLast().exchange();
    var rescreened = returnScreeningEntered(refused.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange())
      .getLast().exchange();
    var reference = venueReturnReference(SOME_EXCHANGE_ID) + ":2";

    // when
    var actual = refundScreeningDecided(rescreened, ScreeningDecision.PROCEED).getLast();

    // then
    assertThat(actual.exchange()).extracting(Exchange::getCurrentState, Exchange::venueReturn)
      .containsExactly(Exchange.Stage.VENUE_RETURN_TRIGGERED, VenueReturnTransfer.requested(reference, 2,
        SOME_SWEPT_AMOUNT, OTHER_REFUND_ADDRESS));
    assertThat(actual.event()).isEqualTo(new VenueReturnRequested(SOME_EXCHANGE_ID, reference, SOME_SWEPT_AMOUNT,
      OTHER_REFUND_ADDRESS));
  }

  @Test
  void shouldRetryATimedOutReturnUnderItsReferenceWithNoScreening() {
    // given
    var timedOut = screenedReturnTimedOutExchange();

    // when
    var actual = retriedAt(timedOut, LATER);

    // then
    assertThat(timedOut.restartsOnRetry()).isFalse();
    assertThat(actual).extracting(Exchange::getCurrentState, exchange -> exchange.refundScreening().number(),
      Exchange::venueReturn)
      .containsExactly(Exchange.Stage.VENUE_RETURN_TRIGGERED, 1, timedOut.venueReturn());
  }

  @Test
  void shouldKeepTheRetryOfAnUnscreenedFailedReturn() {
    // given
    var returning = new ExchangeStateUpdater().apply(returnOrderedExchange(),
      returnOrderedExchange().venueReturnSteps(LATER)).getLast().exchange();
    var failed = new ExchangeStateUpdater().apply(returning, returning.venueReturnResultSteps(
      FAILED_RETURN, LATER)).getLast().exchange();

    // when
    var actual = retriedAt(failed, LATER);

    // then
    assertThat(actual).extracting(Exchange::getCurrentState, Exchange::refundScreening,
      exchange -> exchange.venueReturn().attempt())
      .containsExactly(Exchange.Stage.VENUE_RETURN_TRIGGERED, null, 2);
  }

  @Test
  void shouldReadNoFeeForTheReturnsProceed() {
    // given
    var screening = returnScreeningExchange();

    // when
    var actual = new ExchangeStateUpdater().apply(screening, screening.refundScreeningDecisionSteps(
      SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_SCREENING_DECISION_CLOCK)).getLast().exchange();

    // then
    assertThat(actual.venueReturn()).extracting(VenueReturnTransfer::amount).isEqualTo(SOME_SWEPT_AMOUNT);
    assertThat(actual.returnsFromTheVenue()).isTrue();
  }

  private static Exchange withStagesAt(Instant at, Exchange exchange, Exchange.Stage... stages) {
    var history = new ArrayList<>(exchange.stageHistory());
    for (var stage : stages) {
      history.add(StageHistory.newStage(stage, at));
    }
    return exchange.toBuilder().stageHistory(List.copyOf(history)).build();
  }
}
