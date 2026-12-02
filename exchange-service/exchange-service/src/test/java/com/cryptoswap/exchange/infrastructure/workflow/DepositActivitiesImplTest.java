package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepositActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private DepositActivitiesImpl activities;

  @Test
  void shouldRecordTheSignalledDepositAndSayHowFarItHasCome() {
    // given
    given(commandHandler.recordDeposit(SOME_EXCHANGE_ID, seenDeposit(2))).willReturn(DepositProgress.CONFIRMED);

    // when
    var actual = activities.recordDeposit(SOME_EXCHANGE_ID, DepositSignal.of(seenDeposit(2)));

    // then
    assertThat(actual).isEqualTo(DepositProgress.CONFIRMED);
  }
}
