package com.cryptoswap.compliance.application.controller.screening.mapper;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_DEPOSIT_ADDRESS_SCREENING_REQUEST;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_UNASSIGNED_DEPOSIT_ID;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningSubject;
import java.util.Arrays;
import java.util.List;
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
  void shouldAnswerTheExchangeAndTheDecisionOfTheSameName(Decision decision) {
    // when
    var actual = mapper.toResponse(ScreeningSubject.exchange(SOME_EXCHANGE_ID), decision);

    // then
    assertThat(actual).isEqualTo(new ScreeningDecisionResponse(SOME_EXCHANGE_ID,
      com.cryptoswap.compliance.api.model.Decision.valueOf(decision.name()), null));
  }

  @Test
  void shouldAnswerTheUnassignedDepositItWasAskedAbout() {
    // when
    var actual = mapper.toResponse(ScreeningSubject.unassignedDeposit(SOME_UNASSIGNED_DEPOSIT_ID), Decision.HOLD);

    // then
    assertThat(actual).isEqualTo(new ScreeningDecisionResponse(null, com.cryptoswap.compliance.api.model.Decision.HOLD,
      SOME_UNASSIGNED_DEPOSIT_ID));
  }

  @Test
  void shouldReadTheSubjectARequestNames() {
    // when
    var actual = List.of(mapper.subjectOf(SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST),
      mapper.subjectOf(SOME_DEPOSIT_ADDRESS_SCREENING_REQUEST));

    // then
    assertThat(actual).containsExactly(ScreeningSubject.exchange(SOME_EXCHANGE_ID),
      ScreeningSubject.unassignedDeposit(SOME_UNASSIGNED_DEPOSIT_ID));
  }
}
