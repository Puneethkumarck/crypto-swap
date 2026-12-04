package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VenueOrderActivitiesImplTest {

  private static final VenueOrderSignalMapper MAPPER = Mappers.getMapper(VenueOrderSignalMapper.class);

  @Mock
  private ExchangeCommandHandler commandHandler;

  private VenueOrderActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new VenueOrderActivitiesImpl(commandHandler, MAPPER);
  }

  @Test
  void shouldRequestTheOrderAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(FIRST_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT);
    given(commandHandler.requestVenueOrder(SOME_EXCHANGE_ID, 1)).willReturn(wait);

    // when
    var actual = activities.requestVenueOrder(SOME_EXCHANGE_ID, 1);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldSayNoWaitWhenTheCapStoppedTheExchange() {
    // when
    var actual = activities.requestVenueOrder(SOME_EXCHANGE_ID, 6);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldApplyTheResultAndSayWhatFollows() {
    // given
    given(commandHandler.applyVenueOrder(SOME_EXCHANGE_ID, 1, PART_FILLED_ORDER))
      .willReturn(ConversionStep.POST_THEN_REPRICE);

    // when
    var actual = activities.applyVenueOrder(SOME_EXCHANGE_ID, 1, MAPPER.toSignal(FIRST_ORDER_REFERENCE,
      PART_FILLED_ORDER));

    // then
    assertThat(actual).isEqualTo(ConversionStep.POST_THEN_REPRICE);
  }

  @Test
  void shouldRecordTheTimeout() {
    // when
    activities.venueOrderTimedOut(SOME_EXCHANGE_ID, 1);

    // then
    then(commandHandler).should().venueOrderTimedOut(SOME_EXCHANGE_ID, 1);
  }
}
