package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPosted;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositPostedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;
  @Mock
  private ExtraDepositResults extraDeposits;

  @InjectMocks
  private DepositPostedHandler handler;

  @Test
  void shouldHandTheResultToTheExchangesWorkflow() {
    // given
    var event = new DepositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED);

    // when
    handler.handle(event);

    // then
    then(workflows).should().depositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED);
  }

  @Test
  void shouldHandAnExtraDepositsResultToItsOwnWorkflow() {
    // given
    given(extraDeposits.postingResult(SOME_EXCHANGE_ID, "x:Xabcdef0123:DEPOSIT:1", PostingOutcome.POSTED))
      .willReturn(true);

    // when
    handler.handle(new DepositPosted(SOME_EXCHANGE_ID, "x:Xabcdef0123:DEPOSIT:1", PostingOutcome.POSTED));

    // then
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    willThrow(notStarted).given(workflows)
      .depositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.REFUSED);
    var event = new DepositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.REFUSED);

    // when / then
    assertThatThrownBy(() -> handler.handle(event))
      .isSameAs(notStarted);
  }
}
