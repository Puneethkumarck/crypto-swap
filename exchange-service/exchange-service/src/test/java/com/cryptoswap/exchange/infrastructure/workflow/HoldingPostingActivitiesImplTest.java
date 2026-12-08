package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_POSTING_REFERENCE;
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
class HoldingPostingActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private HoldingPostingActivitiesImpl activities;

  @Test
  void shouldRequestThePostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_HOLDING_POSTING_REFERENCE, SOME_POSTING_TIMEOUT);
    given(commandHandler.requestHoldingPosting(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestHoldingPosting(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheResult() {
    // when
    activities.applyHoldingPosting(SOME_EXCHANGE_ID, PostingOutcome.REFUSED);

    // then
    then(commandHandler).should().applyHoldingPosting(SOME_EXCHANGE_ID, PostingOutcome.REFUSED);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.holdingPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().holdingPostingTimedOut(SOME_EXCHANGE_ID);
  }
}
