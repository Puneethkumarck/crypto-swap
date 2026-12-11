package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecoveryActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  private RecoveryActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new RecoveryActivitiesImpl(commandHandler);
  }

  @Test
  void shouldCarryOutTheOrderAndSayWhatToWaitFor() {
    // given
    var retried = Recovery.retried(new ResultWait(SOME_PAYOUT_REFERENCE + ":2", SOME_PAYOUT_TIMEOUT), 0);
    given(commandHandler.carryOutRecovery(SOME_EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(retried);

    // when
    var actual = activities.carryOut(SOME_EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED);

    // then
    assertThat(actual).isEqualTo(retried);
  }

  @Test
  void shouldAnswerTheStopTheExchangeWaitsIn() {
    // given
    given(commandHandler.stopOf(SOME_EXCHANGE_ID)).willReturn(Optional.of(Exchange.Stage.REFUND_FAILED));

    // when
    var actual = activities.stopOf(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(Exchange.Stage.REFUND_FAILED);
  }
}
