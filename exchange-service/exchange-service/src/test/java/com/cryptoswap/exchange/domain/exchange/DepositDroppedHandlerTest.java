package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class DepositDroppedHandlerTest {

  @Mock
  private ExchangeRepository exchanges;

  @Mock
  private ExchangeWorkflowSignals workflows;

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private DepositDroppedHandler handler;

  @Test
  void shouldHandTheDropToTheExchangesWorkflow() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirmingExchange()));

    // when
    handler.handle(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID));

    // then
    then(workflows).should().depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);
  }

  @Test
  void shouldWriteTheDropOfAnExtraDepositToItsRecord() {
    // given
    var exchange = createdExchange();
    var opened = new ExchangeStateUpdater().apply(exchange, exchange.depositSteps(wrongAssetSeen(0),
      REQUIRED_CONFIRMATIONS, EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(opened));

    // when
    handler.handle(new DepositDropped(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));

    // then
    then(commandHandler).should().dropExtraDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandTheDropToTheWorkflowOfAnExchangeNotRecordedYet() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when
    handler.handle(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID));

    // then
    then(workflows).should().depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldAlertAnOperatorWithoutSignallingWhenTheDepositHasItsConfirmations(CapturedOutput output) {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));

    // when
    handler.handle(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID));

    // then
    then(workflows).shouldHaveNoInteractions();
    assertThat(output.getAll()).containsPattern("ERROR .*Deposit dropped after its confirmations, nothing changed, "
      + "the Exchange waits for an operator exchangeId=" + SOME_EXCHANGE_ID + " transferId=" + SOME_TRANSFER_ID
      + " stage=DEPOSIT_HELD");
  }

  @Test
  void shouldSkipADropNoExchangeHolds() {
    // when
    handler.handle(new DepositDropped(null, SOME_TRANSFER_ID));

    // then
    then(exchanges).shouldHaveNoInteractions();
    then(workflows).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAWorkflowNotStartedYetBeTriedAgain() {
    // given
    var notStarted = ExchangeWorkflowNotStartedException.of(SOME_EXCHANGE_ID, null);
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    willThrow(notStarted).given(workflows).depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

    // when / then
    assertThatThrownBy(() -> handler.handle(new DepositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID)))
      .isSameAs(notStarted);
  }
}
