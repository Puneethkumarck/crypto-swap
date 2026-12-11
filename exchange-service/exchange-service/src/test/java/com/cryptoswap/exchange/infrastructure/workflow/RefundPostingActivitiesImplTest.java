package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingReference;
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
class RefundPostingActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private RefundPostingActivitiesImpl activities;

  @Test
  void shouldRequestThePostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_REFUND_POSTING_REFERENCE, SOME_POSTING_TIMEOUT);
    given(commandHandler.requestRefundPosting(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestRefundPosting(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheResult() {
    // when
    activities.applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID), PostingOutcome.REFUSED);

    // then
    then(commandHandler).should().applyRefundPosting(SOME_EXCHANGE_ID, refundPostingReference(SOME_EXCHANGE_ID),
      PostingOutcome.REFUSED);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.refundPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().refundPostingTimedOut(SOME_EXCHANGE_ID);
  }
}
