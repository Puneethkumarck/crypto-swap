package com.cryptoswap.compliance.domain.screening.model.core;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class AddressScreeningTest {

  private record Identity(int idVersion, int publicIdVersion, boolean idsDistinct) {
  }

  @Test
  void shouldRecordWhatWasScreenedAndDecided() {
    // given
    var expected = new AddressScreening(UUID.randomUUID(), UUID.randomUUID(), SOME_EXCHANGE_ID, null,
      SOME_SCREENING_REFERENCE, Asset.USDT,
      SOME_ETH_ADDRESS, ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT);

    // when
    var actual = AddressScreening.createNew(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID),
      Asset.USDT, SOME_ETH_ADDRESS,
      ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldGiveEachNewScreeningTimeBasedIdsOfItsOwn() {
    // given
    var first = AddressScreening.createNew(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID),
      Asset.USDT, SOME_ETH_ADDRESS,
      ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // when
    var second = AddressScreening.createNew(SOME_SCREENING_REFERENCE, ScreeningSubject.exchange(SOME_EXCHANGE_ID),
      Asset.USDT, SOME_ETH_ADDRESS,
      ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(new Identity(second.id().version(), second.publicId().version(),
      Stream.of(first.id(), first.publicId(), second.id(), second.publicId()).distinct().count() == 4))
      .isEqualTo(new Identity(1, 1, true));
  }

  @ParameterizedTest
  @MethodSource("screeningsWithAMissingField")
  void shouldRefuseAScreeningWithAMissingField(AddressScreening.AddressScreeningBuilder builder, String field) {
    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }

  @Test
  void shouldRefuseAScreeningOfNoSubjectOrOfBoth() {
    // then
    assertThatThrownBy(() -> SOME_ADDRESS_SCREENING.toBuilder().exchangeId(null).build())
      .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SOME_ADDRESS_SCREENING.toBuilder().unassignedDepositId(UUID.randomUUID()).build())
      .isInstanceOf(IllegalArgumentException.class);
  }

  private static Stream<Arguments> screeningsWithAMissingField() {
    return Stream.of(
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().id(null), "id"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().publicId(null), "publicId"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().asset(null), "asset"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().address(null), "address"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().result(null), "result"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().decision(null), "decision"),
      Arguments.of(SOME_ADDRESS_SCREENING.toBuilder().screenedAt(null), "screenedAt"));
  }

  @Test
  void shouldRefuseANewScreeningWithoutAReference() {
    // when / then
    assertThatThrownBy(
      () -> AddressScreening.createNew(null, ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS,
        ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("reference");
  }

  @Test
  void shouldReadAScreeningRecordedBeforeReferences() {
    // when
    var actual = SOME_ADDRESS_SCREENING.toBuilder().reference(null).build();

    // then
    assertThat(actual.reference()).isNull();
  }

  @ParameterizedTest
  @CsvSource({"USDT, 0x94f1b9b64e2932f6a2db338f616844400cd58e8a, true",
    "ETH, 0x94f1b9b64e2932f6a2db338f616844400cd58e8a, false",
    "USDT, 0x94F1B9B64E2932F6A2DB338F616844400CD58E8A, false"})
  void shouldTellWhetherItScreenedTheSameAddress(Asset asset, String address, boolean expected) {
    // when
    var actual = SOME_ADDRESS_SCREENING.screens(ScreeningSubject.exchange(SOME_EXCHANGE_ID), asset, address);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldNotTakeAScreeningOfAnotherExchangeForItsOwn() {
    // when
    var actual = SOME_ADDRESS_SCREENING.screens(ScreeningSubject.exchange(UUID.randomUUID()), Asset.USDT,
      SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldRecordAScreeningOfAnUnassignedDepositUnderTheDeposit() {
    // when
    var actual = AddressScreening.createNew(SOME_SCREENING_REFERENCE,
      ScreeningSubject.unassignedDeposit(SOME_EXCHANGE_ID), Asset.USDT, SOME_ETH_ADDRESS, ScreeningResult.CLEAR,
      Decision.PROCEED, SOME_SCREENED_AT);

    // then
    assertThat(List.of(actual.subject(), actual.screens(ScreeningSubject.exchange(SOME_EXCHANGE_ID), Asset.USDT,
      SOME_ETH_ADDRESS))).containsExactly(ScreeningSubject.unassignedDeposit(SOME_EXCHANGE_ID), false);
  }
}
