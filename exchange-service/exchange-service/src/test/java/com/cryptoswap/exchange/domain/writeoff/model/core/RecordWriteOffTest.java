package com.cryptoswap.exchange.domain.writeoff.model.core;

import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_ORIGIN;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.test.fixtures.InvalidRecordWriteOffProvider;
import com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RecordWriteOffBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class RecordWriteOffTest {

  @Test
  void shouldTakeAWriteOffOfADepositNoExchangeHolds() {
    // when
    var actual = recordWriteOffBuilder().exchangeId(null).depositAddress(WRITE_OFF_DEPOSIT_ADDRESS).build();

    // then
    assertThat(actual).isEqualTo(new RecordWriteOff(WRITE_OFF_ORIGIN, null, WRITE_OFF_DEPOSIT_ADDRESS,
      actual.amount(), actual.creditedAccount(), actual.reason()));
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidRecordWriteOffProvider.class)
  void shouldRefuseAWriteOffThatCannotBePosted(RecordWriteOffBuilder command, String message) {
    // when / then
    assertThatThrownBy(command::build).isInstanceOf(IllegalArgumentException.class).hasMessage(message);
  }
}
