package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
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
class VenueOrderPostingActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private VenueOrderPostingActivitiesImpl activities;

  @Test
  void shouldRequestThePostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(FIRST_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT);
    given(commandHandler.requestVenueOrderPosting(SOME_EXCHANGE_ID, 1)).willReturn(wait);

    // when
    var actual = activities.requestVenueOrderPosting(SOME_EXCHANGE_ID, 1);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheResult() {
    // when
    activities.applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, FIRST_ORDER_POSTING_REFERENCE, PostingOutcome.REFUSED);

    // then
    then(commandHandler).should().applyVenueOrderPosting(SOME_EXCHANGE_ID, 1, FIRST_ORDER_POSTING_REFERENCE,
      PostingOutcome.REFUSED);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);

    // then
    then(commandHandler).should().venueOrderPostingTimedOut(SOME_EXCHANGE_ID, 1);
  }
}
