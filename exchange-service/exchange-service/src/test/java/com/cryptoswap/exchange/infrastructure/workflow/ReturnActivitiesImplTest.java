package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.shortfallOrigin;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.surplusPostingReference;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.COMPLETED_RETURN;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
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
  private static final VenueOrderSignalMapper VENUE_ORDER_MAPPER = Mappers.getMapper(VenueOrderSignalMapper.class);

  @Mock
  private ExchangeCommandHandler commandHandler;

  private ReturnActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new ReturnActivitiesImpl(commandHandler, MAPPER, VENUE_ORDER_MAPPER);
  }

  @Test
  void shouldRequestTheSellBackAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SECOND_ORDER_REFERENCE, SOME_VENUE_ORDER_TIMEOUT);
    given(commandHandler.requestSellBack(SOME_EXCHANGE_ID)).willReturn(Optional.of(wait));

    // when
    var actual = activities.requestSellBack(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldSayNoWaitWhileTheSellBackWaitsForAnAddress() {
    // given
    given(commandHandler.requestSellBack(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when
    var actual = activities.requestSellBack(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldApplyTheSellBackAndSayWhatComesNext() {
    // given
    given(commandHandler.applySellBack(SOME_EXCHANGE_ID, SHORT_SELL_BACK)).willReturn(ConversionStep.POST_THEN_END);

    // when
    var actual = activities.applySellBack(SOME_EXCHANGE_ID, VENUE_ORDER_MAPPER.toSignal(SECOND_ORDER_REFERENCE,
      SHORT_SELL_BACK));

    // then
    assertThat(actual).isEqualTo(ConversionStep.POST_THEN_END);
  }

  @Test
  void shouldRecordTheSellBackTimeout() {
    // when
    activities.sellBackTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().sellBackTimedOut(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldRequestTheSellBackPostingAndSayWhatToWaitFor() {
    // given
    var wait = new ResultWait(SECOND_ORDER_POSTING_REFERENCE, SOME_POSTING_TIMEOUT);
    given(commandHandler.requestSellBackPosting(SOME_EXCHANGE_ID)).willReturn(wait);

    // when
    var actual = activities.requestSellBackPosting(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(wait);
  }

  @Test
  void shouldApplyTheSellBackPostingAndSayHowItEnded() {
    // given
    given(commandHandler.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
      PostingOutcome.POSTED)).willReturn(SellBackPostingEnd.SOLD_BACK);

    // when
    var actual = activities.applySellBackPosting(SOME_EXCHANGE_ID, SECOND_ORDER_POSTING_REFERENCE,
      PostingOutcome.POSTED);

    // then
    assertThat(actual).isEqualTo(SellBackPostingEnd.SOLD_BACK);
  }

  @Test
  void shouldRecordTheSellBackPostingTimeout() {
    // when
    activities.sellBackPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().sellBackPostingTimedOut(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldSettleTheSellBackAndSayWhatToWaitFor() {
    // given
    var settlement = SellBackSettlement.shortfall(shortfallOrigin(SOME_EXCHANGE_ID));
    given(commandHandler.settleSellBack(SOME_EXCHANGE_ID)).willReturn(settlement);

    // when
    var actual = activities.settleSellBack(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(settlement);
  }

  @Test
  void shouldApplyTheShortfallsResult() {
    // when
    activities.applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);

    // then
    then(commandHandler).should().applyShortfall(SOME_EXCHANGE_ID, shortfallOrigin(SOME_EXCHANGE_ID), true);
  }

  @Test
  void shouldApplyTheSurplusPostingsResult() {
    // when
    activities.applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID),
      PostingOutcome.REFUSED);

    // then
    then(commandHandler).should().applySurplusPosting(SOME_EXCHANGE_ID, surplusPostingReference(SOME_EXCHANGE_ID),
      PostingOutcome.REFUSED);
  }

  @Test
  void shouldRecordTheSurplusPostingTimeout() {
    // when
    activities.surplusPostingTimedOut(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().surplusPostingTimedOut(SOME_EXCHANGE_ID);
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
