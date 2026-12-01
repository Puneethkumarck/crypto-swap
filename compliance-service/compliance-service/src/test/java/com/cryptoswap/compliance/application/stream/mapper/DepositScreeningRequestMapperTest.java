package com.cryptoswap.compliance.application.stream.mapper;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_SCREENING_REQUESTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DepositScreeningRequestMapperTest {

  private final DepositScreeningRequestMapper mapper = new DepositScreeningRequestMapperImpl();

  @Test
  void shouldMapTheContractToTheDomainRequest() {
    // when
    var actual = mapper.toDomain(SOME_DEPOSIT_SCREENING_REQUEST);

    // then
    assertThat(actual).isEqualTo(SOME_DEPOSIT_SCREENING_REQUESTED);
  }

  @Test
  void shouldRefuseAnAmountWithMoreDecimalsThanItsAsset() {
    // given
    var request = SOME_DEPOSIT_SCREENING_REQUEST.toBuilder().amount(new BigDecimal("1.0000001")).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(request))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDT has 6 decimals, got 1.0000001");
  }
}
