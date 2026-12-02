package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositNotifiedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;

  @InjectMocks
  private DepositNotifiedHandler handler;

  @Test
  void shouldHandTheDepositToTheExchangesWorkflow() {
    // given
    var event = new DepositNotified(SOME_EXCHANGE_ID, seenDeposit(0));

    // when
    handler.handle(event);

    // then
    then(workflows).should().depositSeen(SOME_EXCHANGE_ID, seenDeposit(0));
  }

  @Test
  void shouldSkipADepositNoExchangeHolds() {
    // given
    var event = new DepositNotified(null, seenDeposit(0));

    // when
    handler.handle(event);

    // then
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows).depositSeen(SOME_EXCHANGE_ID, seenDeposit(0));

    // when / then
    assertThatThrownBy(() -> handler.handle(new DepositNotified(SOME_EXCHANGE_ID, seenDeposit(0))))
      .isSameAs(notStarted);
  }
}
