package com.cryptoswap.compliance.domain.screening.model.core;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.domain.common.model.Asset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AddressScreeningTest {

  private record Identity(int version, boolean distinct) {
  }

  @Test
  void shouldRecordWhatWasScreenedAndDecided() {
    // when
    var actual = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(addressScreeningBuilder()
      .result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build());
  }

  @Test
  void shouldGiveEachRecordedScreeningATimeBasedIdOfItsOwn() {
    // when
    var first = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);
    var second = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(new Identity(first.id().version(), !first.id().equals(second.id())))
      .isEqualTo(new Identity(1, true));
  }

  @ParameterizedTest
  @ValueSource(strings = {"id", "exchangeId", "asset", "address", "result", "decision", "screenedAt"})
  void shouldRefuseAScreeningWithAMissingField(String field) {
    // given
    var builder = addressScreeningBuilder();
    switch (field) {
      case "id" -> builder.id(null);
      case "exchangeId" -> builder.exchangeId(null);
      case "asset" -> builder.asset(null);
      case "address" -> builder.address(null);
      case "result" -> builder.result(null);
      case "decision" -> builder.decision(null);
      default -> builder.screenedAt(null);
    }

    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }
}
