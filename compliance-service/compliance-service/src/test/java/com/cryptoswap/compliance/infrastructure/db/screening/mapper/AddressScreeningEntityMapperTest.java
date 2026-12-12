package com.cryptoswap.compliance.infrastructure.db.screening.mapper;

import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_ADDRESS_SCREENING;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.infrastructure.db.screening.AddressScreeningEntity;
import org.junit.jupiter.api.Test;

class AddressScreeningEntityMapperTest {

  private final AddressScreeningEntityMapper mapper = new AddressScreeningEntityMapperImpl();

  @Test
  void shouldMapAScreeningToAnEntityUnderTheSameId() {
    // given
    var expected = new AddressScreeningEntity();
    expected.setId(SOME_ADDRESS_SCREENING.id());
    expected.setPublicId(SOME_ADDRESS_SCREENING.publicId());
    expected.setExchangeId(SOME_ADDRESS_SCREENING.exchangeId());
    expected.setReference(SOME_ADDRESS_SCREENING.reference());
    expected.setAsset(SOME_ADDRESS_SCREENING.asset());
    expected.setAddress(SOME_ADDRESS_SCREENING.address());
    expected.setResult(SOME_ADDRESS_SCREENING.result());
    expected.setDecision(SOME_ADDRESS_SCREENING.decision());
    expected.setScreenedAt(SOME_ADDRESS_SCREENING.screenedAt());

    // when
    var actual = mapper.toEntity(SOME_ADDRESS_SCREENING);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAnEntityBackToTheSameScreening() {
    // given
    var entity = mapper.toEntity(SOME_ADDRESS_SCREENING);

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_ADDRESS_SCREENING);
  }
}
