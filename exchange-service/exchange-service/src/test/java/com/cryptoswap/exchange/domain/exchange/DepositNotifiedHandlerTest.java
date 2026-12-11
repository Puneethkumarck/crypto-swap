package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.sameAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositNotifiedHandlerTest {

  @Mock
  private ExchangeWorkflowSignals workflows;
  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ExchangeCommandHandler commandHandler;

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
  void shouldRecordAnExtraDepositWithoutTheExchangesWorkflow() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));

    given(commandHandler.recordLaterDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0))).willReturn(new LaterDeposit(false));

    // when
    handler.handle(new DepositNotified(SOME_EXCHANGE_ID, wrongAssetSeen(0)));

    // then
    then(commandHandler).should().recordLaterDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0));
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandTheWorkflowATransferThatKeepsTheAddressOnceTheExchangeFinished() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmedExchange()));
    given(commandHandler.recordLaterDeposit(SOME_EXCHANGE_ID, wrongAssetSeen(0))).willReturn(new LaterDeposit(true));

    // when
    handler.handle(new DepositNotified(SOME_EXCHANGE_ID, wrongAssetSeen(0)));

    // then
    then(workflows).should().depositSeen(SOME_EXCHANGE_ID, wrongAssetSeen(0));
  }

  @Test
  void shouldHandACandidateToTheExchangesWorkflow() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

    // when
    handler.handle(new DepositNotified(SOME_EXCHANGE_ID, sameAssetSeen(0)));

    // then
    then(workflows).should().depositSeen(SOME_EXCHANGE_ID, sameAssetSeen(0));
    then(commandHandler).shouldHaveNoInteractions();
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
