package com.cryptoswap.compliance.infrastructure.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.AddressScreening;
import com.cryptoswap.compliance.domain.screening.Decision;
import com.cryptoswap.compliance.domain.screening.ScreeningResult;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AddressScreeningEntityMapperTest {

  private static final AddressScreening SCREENING = new AddressScreening(
    UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10"), Asset.USDC,
    "0x94f1b9b64e2932f6a2db338f616844400cd58e8a", ScreeningResult.FLAGGED, Decision.HOLD,
    Instant.parse("2026-11-30T10:15:30Z"));

  private final AddressScreeningEntityMapper mapper = new AddressScreeningEntityMapperImpl();

  @Test
  void shouldMapAScreeningToANewEntity() {
    // given
    var expected = new AddressScreeningEntity();
    expected.setExchangeId(SCREENING.exchangeId());
    expected.setAsset(SCREENING.asset());
    expected.setAddress(SCREENING.address());
    expected.setResult(SCREENING.result());
    expected.setDecision(SCREENING.decision());
    expected.setScreenedAt(SCREENING.screenedAt());

    // when
    var actual = mapper.toEntity(SCREENING);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAnEntityBackToTheSameScreening() {
    // given
    var entity = mapper.toEntity(SCREENING);
    entity.setId(UUID.fromString("018f2b6e-1c2d-7a3b-8c4d-5e6f7a8b9c0d"));

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SCREENING);
  }
}
