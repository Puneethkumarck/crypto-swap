package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreened;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositScreenedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;
  @Mock
  private ExtraDepositResults extraDeposits;

  @InjectMocks
  private DepositScreenedHandler handler;

  @Test
  void shouldHandTheDecisionToTheExchangesWorkflow() {
    // given
    var event = new DepositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD);

    // when
    handler.handle(event);

    // then
    then(workflows).should().depositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD);
  }

  @Test
  void shouldHandAnExtraDepositsDecisionToItsRecordOnly() {
    // given
    var reference = SOME_EXCHANGE_ID + ":Xabcdef0123:SCREENING:1";
    given(extraDeposits.screeningResult(SOME_EXCHANGE_ID, reference, ScreeningDecision.PROCEED)).willReturn(true);

    // when
    handler.handle(new DepositScreened(SOME_EXCHANGE_ID, reference, ScreeningDecision.PROCEED));

    // then
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows)
      .depositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    var event = new DepositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.PROCEED);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
