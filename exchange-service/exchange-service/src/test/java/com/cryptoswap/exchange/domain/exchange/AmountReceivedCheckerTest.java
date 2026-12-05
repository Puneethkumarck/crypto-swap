package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.AT_THRESHOLD_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.DRIFTED_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_THRESHOLD;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.WITHIN_THRESHOLD_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.lateDepositScreenedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.FreshQuote;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// The fixtures' screened Exchange was created to send 0.5 BTC for an Estimate of 9.93905 ETH and received 0.5 BTC; with
// the threshold of 0.02, a fresh Estimate below 9.740269 ETH has drifted (#32).
@ExtendWith(MockitoExtension.class)
class AmountReceivedCheckerTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private Estimator estimator;
  @Mock
  private ExchangeCommandHandler commandHandler;

  private AmountReceivedChecker checker;

  @BeforeEach
  void setUp() {
    checker = new AmountReceivedChecker(exchanges, estimator, SOME_APPROVAL_THRESHOLD, commandHandler);
  }

  @ParameterizedTest
  @MethodSource("freshEstimatesThatProceed")
  void shouldProceedWithinTheLimitsAndTheThreshold(CryptoAmount freshReceive) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(freshReceive));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
  }

  @Test
  void shouldWriteNothingWhenItProceeds() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(AT_THRESHOLD_RECEIVE));

    // when
    checker.check(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldAnswerOutsideTheLimitsWhenTheQuoteHasNoEstimate() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(new FreshQuote(BTC_ETH_LIMITS, null));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
  }

  @Test
  void shouldAnswerDriftedWithTheDeadlineBeyondTheThreshold() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(DRIFTED_RECEIVE));
    given(commandHandler.awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE)).willReturn(SOME_APPROVAL_DEADLINE);

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.drifted(SOME_APPROVAL_DEADLINE));
  }

  @Test
  void shouldMoveTheExchangeToAwaitingApprovalWithTheFreshEstimate() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(DRIFTED_RECEIVE));
    given(commandHandler.awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE)).willReturn(SOME_APPROVAL_DEADLINE);

    // when
    checker.check(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE);
  }

  @Test
  void shouldCheckALateDepositAgainstTheEstimateMadeAtCreation() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(lateDepositScreenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(DRIFTED_RECEIVE));
    given(commandHandler.awaitApproval(SOME_EXCHANGE_ID, DRIFTED_RECEIVE)).willReturn(SOME_APPROVAL_DEADLINE);

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.drifted(SOME_APPROVAL_DEADLINE));
  }

  @Test
  void shouldProceedWithALateDepositWithinTheThreshold() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(lateDepositScreenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willReturn(within(WITHIN_THRESHOLD_RECEIVE));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
  }

  @ParameterizedTest
  @MethodSource("answersFromTheRecord")
  void shouldAnswerFromTheRecordWithoutARead(Exchange exchange, AmountCheckResult expected) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

    // when
    var actual = checker.check(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("answersFromTheRecord")
  void shouldAskVenueServiceNothingOnceAnswered(Exchange exchange) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(exchange));

    // when
    checker.check(SOME_EXCHANGE_ID);

    // then
    then(estimator).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldPassOnAFailedRead() {
    // given
    var unavailable = VenueUnavailableException.reported(new IllegalStateException("Venue down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(estimator.quote(BTC_ETH, cryptoAmount("0.5", Asset.BTC))).willThrow(unavailable);

    // when / then
    assertThatThrownBy(() -> checker.check(SOME_EXCHANGE_ID)).isSameAs(unavailable);
  }

  static Stream<CryptoAmount> freshEstimatesThatProceed() {
    return Stream.of(WITHIN_THRESHOLD_RECEIVE, AT_THRESHOLD_RECEIVE, cryptoAmount("10.5", Asset.ETH));
  }

  static Stream<Arguments> answersFromTheRecord() {
    return Stream.of(
      Arguments.of(sweepRefusedExchange(),
        AmountCheckResult.of(AmountCheck.WITHIN_LIMITS)),
      Arguments.of(approvedExchange(),
        AmountCheckResult.drifted(SOME_APPROVAL_DEADLINE)),
      Arguments.of(awaitingApprovalExchange(),
        AmountCheckResult.drifted(SOME_APPROVAL_DEADLINE)),
      Arguments.of(unapprovedRefundingExchange(),
        AmountCheckResult.drifted(SOME_APPROVAL_DEADLINE)),
      Arguments.of(refundAddressMissingExchange(),
        AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS)));
  }

  // A quote within the limits whose Estimate for 0.5 BTC gets the receive amount given.
  private static FreshQuote within(CryptoAmount freshReceive) {
    return new FreshQuote(BTC_ETH_LIMITS, new Estimate(BTC_ETH_SEND_ESTIMATE.pair(), BTC_ETH_SEND_ESTIMATE.side(),
      BTC_ETH_SEND_ESTIMATE.send(), freshReceive, BTC_ETH_LIMITS));
  }
}
