package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueCreditActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private VenueCreditActivitiesImpl activities;

  @Test
  void shouldRequestTheCreditAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SOME_VENUE_CREDIT_REFERENCE, SOME_VENUE_CREDIT_TIMEOUT);
    given(commandHandler.requestVenueCredit(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestVenueCredit(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheCredit() {
    // when
    activities.applyVenueCredit(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().applyVenueCredit(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.venueCreditTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().venueCreditTimedOut(SOME_EXCHANGE_ID);
  }
}
