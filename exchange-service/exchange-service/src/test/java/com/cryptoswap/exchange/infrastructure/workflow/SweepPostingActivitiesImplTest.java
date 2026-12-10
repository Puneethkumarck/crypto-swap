package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SweepPostingActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private SweepPostingActivitiesImpl activities;

  @Test
  void shouldRequestTheSweepPostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_SWEEP_POSTING_REFERENCE, SOME_POSTING_TIMEOUT);
    given(commandHandler.requestSweepPosting(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestSweepPosting(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheResult() {
    // when
    activities.applySweepPosting(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);

    // then
    then(commandHandler).should().applySweepPosting(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE,
      PostingOutcome.REFUSED);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.sweepPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().sweepPostingTimedOut(SOME_EXCHANGE_ID);
  }
}
