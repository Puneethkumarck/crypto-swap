package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCredited;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueCreditedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;

  @InjectMocks
  private VenueCreditedHandler handler;

  @Test
  void shouldHandTheCreditToTheExchangesWorkflow() {
    // given
    var event = new VenueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE);

    // when
    handler.handle(event);

    // then
    then(workflows).should().venueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE);
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows).venueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE);
    var event = new VenueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
