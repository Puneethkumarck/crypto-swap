package com.cryptoswap.compliance.application.controller.screening.mapper;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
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
  void shouldAnswerWithTheExchangeIdAndDecision(Decision decision) {
    // when
    var actual = mapper.toResponse(SOME_EXCHANGE_ID, decision);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new ScreeningDecisionResponse(SOME_EXCHANGE_ID,
      com.cryptoswap.compliance.api.model.Decision.valueOf(decision.name())));
  }
}
