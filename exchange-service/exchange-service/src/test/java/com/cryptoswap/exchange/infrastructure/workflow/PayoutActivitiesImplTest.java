package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PayoutActivitiesImplTest {

  private static final PayoutSignalMapper MAPPER = Mappers.getMapper(PayoutSignalMapper.class);

  @Mock
  private ExchangeCommandHandler commandHandler;

  private PayoutActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new PayoutActivitiesImpl(commandHandler, MAPPER);
  }

  @Test
  void shouldRequestThePayoutAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_TIMEOUT);
    given(commandHandler.requestPayout(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestPayout(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldSayNoWaitWhenThereWasNothingToPayOut() {
    // when
    var actual = activities.requestPayout(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldApplyTheResultAndSayHowThePayoutStands() {
    // given
    given(commandHandler.applyPayout(SOME_EXCHANGE_ID, COMPLETED_PAYOUT)).willReturn(PayoutOutcome.COMPLETED);

    // when
    var actual = activities.applyPayout(SOME_EXCHANGE_ID, MAPPER.toSignal(SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT));

    // then
    assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.payoutTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().payoutTimedOut(SOME_EXCHANGE_ID);
  }
}
