package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderSettled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueOrderSettledHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;

  @InjectMocks
  private VenueOrderSettledHandler handler;

  @Test
  void shouldHandTheResultToTheExchangesWorkflow() {
    // given
    var event = new VenueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, PART_FILLED_ORDER);

    // when
    handler.handle(event);

    // then
    then(workflows).should().venueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, PART_FILLED_ORDER);
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows).venueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE,
      PART_FILLED_ORDER);
    var event = new VenueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, PART_FILLED_ORDER);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
