package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReturnActivitiesImplTest {

  private static final PayoutSignalMapper MAPPER = Mappers.getMapper(PayoutSignalMapper.class);

  @Mock
  private ExchangeCommandHandler commandHandler;

  private ReturnActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new ReturnActivitiesImpl(commandHandler, MAPPER);
  }

  @Test
  void shouldRequestTheReturnAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(venueReturnReference(SOME_EXCHANGE_ID), SOME_PAYOUT_TIMEOUT);
    given(commandHandler.requestVenueReturn(SOME_EXCHANGE_ID)).willReturn(Optional.of(wait));

    // when
    var actual = activities.requestVenueReturn(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldSayNoWaitWhileTheReturnWaitsForAnAddress() {
    // given
    given(commandHandler.requestVenueReturn(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when
    var actual = activities.requestVenueReturn(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldApplyTheResultAndSayHowTheReturnStands() {
    // given
    given(commandHandler.applyVenueReturn(SOME_EXCHANGE_ID, COMPLETED_RETURN)).willReturn(PayoutOutcome.COMPLETED);

    // when
    var actual = activities.applyVenueReturn(SOME_EXCHANGE_ID,
      MAPPER.toSignal(venueReturnReference(SOME_EXCHANGE_ID), COMPLETED_RETURN));

    // then
    assertThat(actual).isEqualTo(PayoutOutcome.COMPLETED);
  }

  @Test
  void shouldRecordTheReturnTimeout() {
    // when
    activities.venueReturnTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().venueReturnTimedOut(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldRequestTheReturnPostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(venueReturnPostingReference(SOME_EXCHANGE_ID), SOME_POSTING_TIMEOUT);
    given(commandHandler.requestVenueReturnPosting(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestVenueReturnPosting(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheReturnPostingResult() {
    // when
    activities.applyVenueReturnPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);

    // then
    then(commandHandler).should().applyVenueReturnPosting(SOME_EXCHANGE_ID, PostingOutcome.POSTED);
  }

  @Test
  void shouldRecordTheReturnPostingTimeout() {
    // when
    activities.venueReturnPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().venueReturnPostingTimedOut(SOME_EXCHANGE_ID);
  }
}
