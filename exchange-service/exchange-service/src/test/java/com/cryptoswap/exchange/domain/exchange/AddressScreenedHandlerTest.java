package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreened;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AddressScreenedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;
  @Mock
  private ExtraDepositResults extraDeposits;

  @InjectMocks
  private AddressScreenedHandler handler;

  @Test
  void shouldHandTheDecisionToTheExchangesWorkflow() {
    // given
    var event = new AddressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.REFUSE);

    // when
    handler.handle(event);

    // then
    then(workflows).should().addressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.REFUSE);
  }

  @Test
  void shouldHandAnExtraDepositsDecisionToItsWorkflowOnly() {
    // given
    var reference = SOME_EXCHANGE_ID + ":X0123456789:ADDRESS:1";
    given(extraDeposits.screeningResult(SOME_EXCHANGE_ID, reference, ScreeningDecision.PROCEED)).willReturn(true);
    var event = new AddressScreened(SOME_EXCHANGE_ID, reference, ScreeningDecision.PROCEED);

    // when
    handler.handle(event);

    // then
    then(extraDeposits).should().screeningResult(SOME_EXCHANGE_ID, reference, ScreeningDecision.PROCEED);
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows)
      .addressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    var event = new AddressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
