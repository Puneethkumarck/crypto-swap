package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.infrastructure.workflow.DepositSignal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class DepositSignalMapperTest {

  private final DepositSignalMapper mapper = Mappers.getMapper(DepositSignalMapper.class);

  @Test
  void shouldCarryTheDepositAsPlainValues() {
    // given
    var expected = new DepositSignal(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 1);

    // when
    var actual = mapper.toSignal(seenDeposit(1));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldGiveBackTheDepositItCarries() {
    // given
    var signal = new DepositSignal(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, new BigDecimal("0.5"), Asset.BTC, 3);

    // when
    var actual = mapper.toSeenDeposit(signal);

    // then
    assertThat(actual).isEqualTo(seenDeposit(3));
  }
}
