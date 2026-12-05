package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.AmountReceivedChecker;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.SweepRequester;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SweepActivitiesImplTest {

  @Mock
  private AmountReceivedChecker amountReceivedChecker;
  @Mock
  private SweepRequester sweepRequester;
  @Mock
  private ExchangeCommandHandler commandHandler;

  private SweepActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new SweepActivitiesImpl(amountReceivedChecker, sweepRequester, commandHandler,
      Mappers.getMapper(TransferSignalMapper.class));
  }

  @Test
  void shouldGiveTheCheckOfTheAmountReceived() {
    // given
    given(amountReceivedChecker.check(SOME_EXCHANGE_ID))
      .willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));

    // when
    var actual = activities.checkAmountReceived(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
  }

  @Test
  void shouldRequestTheSweepAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT);
    given(sweepRequester.requestSweep(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestSweep(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheResultWithItsHashAndFee() {
    // given
    var signal = new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
      SOME_SWEEP_FEE.value(), SOME_SWEEP_FEE.asset());

    // when
    activities.applySweep(SOME_EXCHANGE_ID, signal);

    // then
    then(commandHandler).should().applySweep(SOME_EXCHANGE_ID, COMPLETED_SWEEP);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.sweepTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().sweepTimedOut(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldSayWhatToWaitForWhenTheSweepWasRequestedAfterAll() {
    // given
    var wait = new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT);
    given(commandHandler.sweepUnrequested(SOME_EXCHANGE_ID, "cause")).willReturn(Optional.of(wait));

    // when
    var actual = activities.sweepUnrequested(SOME_EXCHANGE_ID, "cause");

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldGiveNothingToWaitForOnceTheExchangeIsStopped() {
    // given
    given(commandHandler.sweepUnrequested(SOME_EXCHANGE_ID, "cause")).willReturn(Optional.empty());

    // when
    var actual = activities.sweepUnrequested(SOME_EXCHANGE_ID, "cause");

    // then
    assertThat(actual).isNull();
  }
}
