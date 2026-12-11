package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_DEADLINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  private DepositActivitiesImpl activities;

  @BeforeEach
  void setUp() {
    activities = new DepositActivitiesImpl(commandHandler, Mappers.getMapper(DepositSignalMapper.class));
  }

  @Test
  void shouldRecordTheSignalledDepositAndSayHowFarItHasCome() {
    // given
    given(commandHandler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2))).willReturn(DepositProgress.CONFIRMED);
    var signal = new DepositSignal(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 2);

    // when
    var actual = activities.recordDeposit(SOME_EXCHANGE_ID, signal);

    // then
    assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
  }

  @Test
  void shouldRecordALaterDepositAndSayWhetherItKeepsTheAddress() {
    // given
    given(commandHandler.recordLaterDeposit(SOME_EXCHANGE_ID, seenDeposit(2))).willReturn(new LaterDeposit(true));
    var signal = new DepositSignal(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 2);

    // when
    var actual = activities.recordLaterDeposit(SOME_EXCHANGE_ID, signal);

    // then
    assertThat(actual).isEqualTo(new LaterDeposit(true));
  }

  @Test
  void shouldApplyTheDropAndSayHowFarTheDepositHasCome() {
    // given
    given(commandHandler.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);

    // when
    var actual = activities.dropDeposit(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

    // then
    assertThat(actual).isEqualTo(DepositProgress.WAITING);
  }

  @Test
  void shouldExpireTheExchangeAndSayWhenItsLateDepositWindowEnds() {
    // given
    given(commandHandler.expire(SOME_EXCHANGE_ID)).willReturn(SOME_LATE_DEPOSIT_DEADLINE);

    // when
    var actual = activities.expire(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SOME_LATE_DEPOSIT_DEADLINE);
  }
}
