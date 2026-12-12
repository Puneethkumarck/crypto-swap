package com.cryptoswap.compliance.application.controller.screening.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RecipientAddressScreeningMapperTest {

  private final RecipientAddressScreeningMapper mapper = new RecipientAddressScreeningMapperImpl();

  @Test
  void shouldMapEveryContractAssetToTheDomainAssetOfTheSameName() {
    // when
    var actual = Arrays.stream(com.cryptoswap.compliance.api.model.Asset.values()).map(mapper::toDomain).toList();

    // then
    assertThat(actual).containsExactly(Asset.BTC, Asset.ETH, Asset.USDT, Asset.USDC);
  }

  @ParameterizedTest
  @EnumSource(Decision.class)
  void shouldAnswerTheDecisionOfTheSameName(Decision decision) {
    // when
    var actual = mapper.toResponse(decision);

    // then
    assertThat(actual).isEqualTo(com.cryptoswap.compliance.api.model.Decision.valueOf(decision.name()));
  }
}
