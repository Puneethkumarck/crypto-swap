package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingClaimedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.ordered;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.screenedExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SECOND_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_DECISION_TIME;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.retriedAt;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.returnScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.screenedRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefundRequesterTest {

  private static final Clock LATER = Clock.fixed(SOME_REFUND_SCREENING_DECISION_TIME.plusSeconds(60),
    ZoneOffset.UTC);

  private static final Optional<ResultWait> REFUND_WAIT = Optional.of(new ResultWait(SOME_REFUND_REFERENCE,
    SOME_REFUND_TIMEOUT));

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private RefundFeeProvider refundFees;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private RefundRequester requester;

  @Test
  void shouldRequestTheRefundLessTheFeeEstimateOfTheDepositsAsset() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE))
      .willReturn(REFUND_WAIT);

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
  }

  @Test
  void shouldRequestARefundOrderedFromCustodyAfterAFailedSweep() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered(sweepRefusedExchange(),
      SOME_REFUND_ORDER)));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.requestRefund(SOME_EXCHANGE_ID, RefundReason.EXCHANGE_FAILED, SOME_REFUND_FEE_ESTIMATE))
      .willReturn(REFUND_WAIT);

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, RefundReason.EXCHANGE_FAILED);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
  }

  @Test
  void shouldStopWithoutReadingTheFeeWhenNoRefundAddressIsOnFile() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(
      screenedExchangeWithoutRefundAddress()));
    given(commandHandler.stopWithoutRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_REASON)).willReturn(
      Optional.empty());

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEmpty();
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldRequestTheRefundLessTheFeeEstimateOnceARefundAddressIsGiven() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundAddressGivenExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE))
      .willReturn(REFUND_WAIT);

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
  }

  @Test
  void shouldReadTheFeeAgainForAClaimAfterTheMoveToTheHoldingWallet() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingClaimedExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE))
      .willReturn(REFUND_WAIT);

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
  }

  @Test
  void shouldReadNothingWhileARefundAddressIsWanted() {
    // given
    var pending = refundAddressMissingExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(commandHandler.refundWait(pending)).willReturn(Optional.empty());

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEmpty();
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadNothingOnceTheRefundIsDecided() {
    // given
    var refunding = refundingExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refunding));
    given(commandHandler.refundWait(refunding)).willReturn(REFUND_WAIT);

    // when
    var actual = requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(REFUND_WAIT);
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingWhenCustodyServiceCannotGiveTheFee() {
    // given
    var unavailable = DependencyUnavailableException.of("custody-service", 503, new IllegalStateException("down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(unavailable);

    // when / then
    assertThatThrownBy(() -> requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON)).isSameAs(unavailable);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSayWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> requester.requestRefund(SOME_EXCHANGE_ID, SOME_REFUND_REASON))
      .isInstanceOf(ExchangeNotFoundException.class);
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadTheFeeEstimateBeforeApplyingAProceed() {
    // given
    var wait = RefundScreeningEnd.refundRequested(new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundScreeningExchange()));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_REFUND_FEE_ESTIMATE);
    given(commandHandler.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED, SOME_REFUND_FEE_ESTIMATE)).willReturn(wait);

    // when
    var actual = requester.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @ParameterizedTest
  @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
  void shouldReadNoFeeEstimateForAnyOtherDecision(ScreeningDecision decision) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundScreeningExchange()));
    given(commandHandler.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, decision, null))
      .willReturn(RefundScreeningEnd.stopped());

    // when
    requester.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, decision);

    // then
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadNoFeeEstimateForAFailedRefundSentAgain() {
    // given
    var rescreened = retriedAt(screenedRefundFailedExchange(), LATER);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(rescreened));
    given(commandHandler.applyRefundScreening(SOME_EXCHANGE_ID, SECOND_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED, null)).willReturn(RefundScreeningEnd.ignored());

    // when
    requester.applyRefundScreening(SOME_EXCHANGE_ID, SECOND_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED);

    // then
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadNoFeeEstimateForTheReturnFromTheVenue() {
    // given
    var end = RefundScreeningEnd.refundRequested(new ResultWait(venueReturnReference(SOME_EXCHANGE_ID),
      SOME_PAYOUT_TIMEOUT));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(returnScreeningExchange()));
    given(commandHandler.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED, null)).willReturn(end);

    // when
    var actual = requester.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED);

    // then
    assertThat(actual).isEqualTo(end);
    then(refundFees).shouldHaveNoInteractions();
  }

  @Test
  void shouldReadNoFeeEstimateForADecisionNoLongerAwaited() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedRefundingExchange()));
    given(commandHandler.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED, null)).willReturn(RefundScreeningEnd.ignored());

    // when
    requester.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED);

    // then
    then(refundFees).shouldHaveNoInteractions();
  }
}
