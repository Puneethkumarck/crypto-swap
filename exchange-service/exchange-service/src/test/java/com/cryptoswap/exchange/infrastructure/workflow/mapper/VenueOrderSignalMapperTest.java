package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_ORDER_FAILURE;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.VenueOrderSignal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class VenueOrderSignalMapperTest {

  private final VenueOrderSignalMapper mapper = Mappers.getMapper(VenueOrderSignalMapper.class);

  @Test
  void shouldCarryACompletedOrdersFiguresWithTheirAssets() {
    // when
    var actual = mapper.toSignal(FIRST_ORDER_REFERENCE, PART_FILLED_ORDER);

    // then
    assertThat(actual).isEqualTo(new VenueOrderSignal(FIRST_ORDER_REFERENCE, VenueOrderOutcome.COMPLETED,
      SOME_BINANCE_ORDER_ID, Asset.BTC, new BigDecimal("0.3"), new BigDecimal("0.2"), new BigDecimal("0.19"),
      Asset.ETH, new BigDecimal("4.8"), new BigDecimal("0.0048"), null));
  }

  @Test
  void shouldCarryOnlyTheReasonOfAFailedOrder() {
    // when
    var actual = mapper.toSignal(FIRST_ORDER_REFERENCE, FAILED_ORDER);

    // then
    assertThat(actual).isEqualTo(new VenueOrderSignal(FIRST_ORDER_REFERENCE, VenueOrderOutcome.FAILED, null, null,
      null, null, null, null, null, null, SOME_ORDER_FAILURE));
  }

  @Test
  void shouldGiveACompletedResultBack() {
    // when
    var actual = mapper.toResult(mapper.toSignal(FIRST_ORDER_REFERENCE, PART_FILLED_ORDER));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(PART_FILLED_ORDER);
  }

  @Test
  void shouldGiveAFailedResultBack() {
    // when
    var actual = mapper.toResult(mapper.toSignal(FIRST_ORDER_REFERENCE, FAILED_ORDER));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(FAILED_ORDER);
  }
}
