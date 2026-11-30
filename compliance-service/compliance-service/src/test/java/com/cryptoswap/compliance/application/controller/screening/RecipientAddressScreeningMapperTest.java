package com.cryptoswap.compliance.application.controller.screening;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.Decision;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RecipientAddressScreeningMapperTest {

  private static final UUID EXCHANGE_ID = UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10");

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
  void shouldAnswerWithTheExchangeIdAndDecision(Decision decision) {
    // when
    var actual = mapper.toResponse(EXCHANGE_ID, decision);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new ScreeningDecisionResponse(EXCHANGE_ID,
      com.cryptoswap.compliance.api.model.Decision.valueOf(decision.name())));
  }
}
