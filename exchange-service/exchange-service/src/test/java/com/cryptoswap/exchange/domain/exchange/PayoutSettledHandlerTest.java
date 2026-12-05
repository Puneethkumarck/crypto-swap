package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutSettled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PayoutSettledHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;

  @InjectMocks
  private PayoutSettledHandler handler;

  @Test
  void shouldHandTheResultToTheExchangesWorkflow() {
    // given
    var event = new PayoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);

    // when
    handler.handle(event);

    // then
    then(workflows).should().payoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows).payoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);
    var event = new PayoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
