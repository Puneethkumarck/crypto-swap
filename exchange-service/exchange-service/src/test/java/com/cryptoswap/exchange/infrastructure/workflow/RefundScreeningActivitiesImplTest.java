package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.RefundRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefundScreeningActivitiesImplTest {

  @Mock
  private RefundRequester refundRequester;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private RefundScreeningActivitiesImpl activities;

  @Test
  void shouldRequestTheScreeningAndSayWhatTheWorkflowWaitsFor() {
    // given
    var start = RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
      SOME_REFUND_SCREENING_TIMEOUT));
    given(commandHandler.requestRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_REASON)).willReturn(start);

    // when
    var actual = activities.requestRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_REASON);

    // then
    assertThat(actual).isEqualTo(start);
  }

  @Test
  void shouldRequestTheReturnsScreeningAndSayWhatTheWorkflowWaitsFor() {
    // given
    var start = RefundScreeningStart.screening(new ResultWait(SOME_REFUND_SCREENING_REFERENCE,
      SOME_REFUND_SCREENING_TIMEOUT));
    given(commandHandler.requestVenueReturnScreening(SOME_EXCHANGE_ID)).willReturn(start);

    // when
    var actual = activities.requestVenueReturnScreening(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(start);
  }

  @Test
  void shouldApplyTheDecisionThroughTheRequesterWhichReadsTheFee() {
    // given
    var end = RefundScreeningEnd.refundRequested(new ResultWait(SOME_REFUND_REFERENCE, SOME_REFUND_TIMEOUT));
    given(refundRequester.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED)).willReturn(end);

    // when
    var actual = activities.applyRefundScreening(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED);

    // then
    assertThat(actual).isEqualTo(end);
  }

  @Test
  void shouldRecordTheTimeoutOfTheScreening() {
    // when
    activities.refundScreeningTimedOut(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE);

    // then
    then(commandHandler).should().refundScreeningTimedOut(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE);
  }
}
