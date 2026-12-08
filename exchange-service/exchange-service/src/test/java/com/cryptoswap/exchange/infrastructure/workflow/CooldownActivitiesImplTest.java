package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_KEEPING_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CooldownActivitiesImplTest {

  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private CooldownActivitiesImpl activities;

  @Test
  void shouldGiveWhenTheCooldownEnds() {
    // given
    given(commandHandler.startCooldown(SOME_EXCHANGE_ID)).willReturn(SOME_COOLDOWN_END);

    // when
    var actual = activities.startCooldown(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo(SOME_COOLDOWN_END);
  }

  @Test
  void shouldReleaseTheAddressThroughTheHandler() {
    // when
    activities.releaseAddress(SOME_EXCHANGE_ID);

    // then
    then(commandHandler).should().releaseAddress(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldKeepTheAddressThroughTheHandler() {
    // when
    activities.holdAddress(SOME_EXCHANGE_ID, SOME_KEEPING_TRANSFER_ID);

    // then
    then(commandHandler).should().holdAddress(SOME_EXCHANGE_ID, SOME_KEEPING_TRANSFER_ID);
  }
}
