package com.cryptoswap.compliance.domain.screening.model.core;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AddressScreeningTest {

  private record Identity(int version, boolean distinct) {
  }

  @Test
  void shouldRecordWhatWasScreenedAndDecided() {
    // given
    var expected = addressScreeningBuilder().result(ScreeningResult.CLEAR).decision(Decision.PROCEED).build();

    // when
    var actual = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id").isEqualTo(expected);
  }

  @Test
  void shouldGiveEachRecordedScreeningATimeBasedIdOfItsOwn() {
    // given
    var first = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // when
    var second = AddressScreening.record(SOME_EXCHANGE_ID, Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(new Identity(second.id().version(), !first.id().equals(second.id())))
      .isEqualTo(new Identity(1, true));
  }

  @ParameterizedTest
  @MethodSource("screeningsWithAMissingField")
  void shouldRefuseAScreeningWithAMissingField(AddressScreening.AddressScreeningBuilder builder, String field) {
    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }

  private static Stream<Arguments> screeningsWithAMissingField() {
    return Stream.of(
      Arguments.of(addressScreeningBuilder().id(null), "id"),
      Arguments.of(addressScreeningBuilder().exchangeId(null), "exchangeId"),
      Arguments.of(addressScreeningBuilder().asset(null), "asset"),
      Arguments.of(addressScreeningBuilder().address(null), "address"),
      Arguments.of(addressScreeningBuilder().result(null), "result"),
      Arguments.of(addressScreeningBuilder().decision(null), "decision"),
      Arguments.of(addressScreeningBuilder().screenedAt(null), "screenedAt"));
  }
}
