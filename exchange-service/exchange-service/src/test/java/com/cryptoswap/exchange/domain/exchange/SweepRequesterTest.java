package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retried;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepUnrequestedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SweepRequesterTest {

  private static final ResultWait SWEEP_WAIT = new ResultWait(SOME_SWEEP_REFERENCE, SOME_SWEEP_TIMEOUT);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private FundingAddressProvider fundingAddresses;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private SweepRequester requester;

  @Test
  void shouldRequestTheSweepToTheFundingAddressOfTheDepositsAsset() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(fundingAddresses.fundingAddressOf(Asset.BTC)).willReturn(SOME_FUNDING_ADDRESS);
    given(commandHandler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS)).willReturn(SWEEP_WAIT);

    // when
    var actual = requester.requestSweep(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SWEEP_WAIT);
  }

  @Test
  void shouldRequestASweepRestartedByAnOperator() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(retried(sweepUnrequestedExchange())));
    given(fundingAddresses.fundingAddressOf(Asset.BTC)).willReturn(SOME_FUNDING_ADDRESS);
    given(commandHandler.requestSweep(SOME_EXCHANGE_ID, SOME_FUNDING_ADDRESS)).willReturn(SWEEP_WAIT);

    // when
    var actual = requester.requestSweep(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SWEEP_WAIT);
  }

  @Test
  void shouldAskVenueServiceNothingOnceTheSweepIsRequested() {
    // given
    var sweeping = sweepingExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(sweeping));
    given(commandHandler.sweepWait(sweeping)).willReturn(SWEEP_WAIT);

    // when
    var actual = requester.requestSweep(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SWEEP_WAIT);
    then(fundingAddresses).shouldHaveNoInteractions();
  }

  @Test
  void shouldChangeNothingWhenVenueServiceCannotGiveTheAddress() {
    // given
    var unavailable = VenueUnavailableException.reported(new IllegalStateException("Venue down"));
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    given(fundingAddresses.fundingAddressOf(Asset.BTC)).willThrow(unavailable);

    // when / then
    assertThatThrownBy(() -> requester.requestSweep(SOME_EXCHANGE_ID))
      .isSameAs(unavailable);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldSayWhenNoExchangeHasTheId() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> requester.requestSweep(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
    then(fundingAddresses).shouldHaveNoInteractions();
  }
}
