package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScreeningActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private ScreeningActivitiesImpl activities;

  @Test
  void shouldRequestTheScreeningAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_SCREENING_REFERENCE, SOME_SCREENING_TIMEOUT);
    given(commandHandler.requestScreening(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestScreening(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheDecision() {
    // when
    activities.applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);

    // then
    then(commandHandler).should().applyScreening(SOME_EXCHANGE_ID, ScreeningDecision.HOLD);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.screeningTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().screeningTimedOut(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldAnswerTheReviewOutcomeOnRecord() {
    // given
    given(commandHandler.reviewOutcome(SOME_EXCHANGE_ID)).willReturn(ReviewOutcome.REFUND);

    // when
    var actual = activities.reviewOutcome(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(ReviewOutcome.REFUND);
  }
}
