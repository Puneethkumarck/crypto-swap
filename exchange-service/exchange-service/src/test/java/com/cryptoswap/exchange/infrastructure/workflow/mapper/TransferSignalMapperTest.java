package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.infrastructure.workflow.TransferSignal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class TransferSignalMapperTest {

  private final TransferSignalMapper mapper = Mappers.getMapper(TransferSignalMapper.class);

  @Test
  void shouldCarryTheHashAndTheFeeInItsAsset() {
    // when
    var actual = mapper.toSignal(SOME_SWEEP_REFERENCE, COMPLETED_SWEEP);

    // then
    assertThat(actual).isEqualTo(new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
      SOME_SWEEP_FEE.value(), Asset.BTC));
  }

  @Test
  void shouldCarryNoFeeWhenNoneWasReported() {
    // when
    var actual = mapper.toSignal(SOME_SWEEP_REFERENCE, FAILED_SWEEP);

    // then
    assertThat(actual).isEqualTo(new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.FAILED, null, null, null));
  }

  @Test
  void shouldGiveTheResultBack() {
    // given
    var signal = new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
      new BigDecimal("0.002"), Asset.ETH);

    // when
    var actual = mapper.toResult(signal);

    // then
    assertThat(actual).isEqualTo(new TransferResult(TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
      new CryptoAmount(new BigDecimal("0.002"), Asset.ETH)));
  }

  @Test
  void shouldGiveNoFeeBackWithoutItsAsset() {
    // given
    var signal = new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.COMPLETED, SOME_SWEEP_HASH,
      new BigDecimal("0.002"), null);

    // when
    var actual = mapper.toResult(signal);

    // then
    assertThat(actual).isEqualTo(new TransferResult(TransferOutcome.COMPLETED, SOME_SWEEP_HASH, null));
  }
}
