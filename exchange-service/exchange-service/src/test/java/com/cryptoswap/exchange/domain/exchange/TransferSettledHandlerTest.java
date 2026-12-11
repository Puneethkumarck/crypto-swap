package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferSettledHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;
  @Mock
  private ExtraDepositResults extraDeposits;

  @InjectMocks
  private TransferSettledHandler handler;

  @Test
  void shouldHandTheResultToTheExchangesWorkflow() {
    // given
    var event = new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, COMPLETED_SWEEP);

    // when
    handler.handle(event);

    // then
    then(workflows).should().transferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, COMPLETED_SWEEP);
  }

  @Test
  void shouldHandAnExtraDepositsReturnToItsOwnWorkflow() {
    // given
    given(extraDeposits.transferResult(SOME_EXCHANGE_ID, "x:Xabcdef0123:RETURN:1", COMPLETED_SWEEP)).willReturn(true);

    // when
    handler.handle(new TransferSettled(SOME_EXCHANGE_ID, "x:Xabcdef0123:RETURN:1", COMPLETED_SWEEP));

    // then
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows).transferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP);
    var event = new TransferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
