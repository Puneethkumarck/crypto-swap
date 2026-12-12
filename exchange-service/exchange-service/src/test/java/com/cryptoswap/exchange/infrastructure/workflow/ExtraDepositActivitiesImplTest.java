package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositStepper;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExtraDepositActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;
  @Mock
  private ExtraDepositStepper stepper;
  @Mock
  private TransferSignalMapper mapper;

  private ExtraDepositActivitiesImpl activities;

  @BeforeEach
  void createActivities() {
    activities = new ExtraDepositActivitiesImpl(commandHandler, stepper, mapper);
  }

  @Test
  void shouldWakeTheDepositUpThroughTheStepper() {
    // when
    activities.wakeUp(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK.instant());

    // then
    then(stepper).should().wakeUp(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK.instant());
  }

  @Test
  void shouldApplyAScreeningDecisionThroughTheStepper() {
    // given
    var reference = SOME_EXCHANGE_ID + ":X0123456789:ADDRESS:1";

    // when
    activities.applyScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, new ScreeningSignal(reference,
      ScreeningDecision.REFUSE));

    // then
    then(stepper).should().applyScreening(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, reference, ScreeningDecision.REFUSE);
    then(commandHandler).shouldHaveNoInteractions();
  }
}
