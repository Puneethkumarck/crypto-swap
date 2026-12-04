package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.PayoutSignal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class PayoutSignalMapperTest {

  private final PayoutSignalMapper mapper = Mappers.getMapper(PayoutSignalMapper.class);

  @Test
  void shouldCarryACompletedPayoutsFiguresWithTheirAsset() {
    // when
    var actual = mapper.toSignal(SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);

    // then
    assertThat(actual).isEqualTo(new PayoutSignal(SOME_PAYOUT_REFERENCE, PayoutOutcome.COMPLETED, Asset.ETH,
      new BigDecimal("8.07470021"), SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, new BigDecimal("0.0004"), null));
  }

  @Test
  void shouldCarryTheAmountAndReasonOfAFailedPayout() {
    // when
    var actual = mapper.toSignal(SOME_PAYOUT_REFERENCE, FAILED_PAYOUT);

    // then
    assertThat(actual).isEqualTo(new PayoutSignal(SOME_PAYOUT_REFERENCE, PayoutOutcome.FAILED, Asset.ETH,
      new BigDecimal("8.07470021"), null, null, null, SOME_PAYOUT_FAILURE));
  }

  @Test
  void shouldGiveACompletedResultBack() {
    // when
    var actual = mapper.toResult(mapper.toSignal(SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT));

    // then
    assertThat(actual).isEqualTo(COMPLETED_PAYOUT);
  }

  @Test
  void shouldGiveAFailedResultBack() {
    // when
    var actual = mapper.toResult(mapper.toSignal(SOME_PAYOUT_REFERENCE, FAILED_PAYOUT));

    // then
    assertThat(actual).isEqualTo(FAILED_PAYOUT);
  }
}
