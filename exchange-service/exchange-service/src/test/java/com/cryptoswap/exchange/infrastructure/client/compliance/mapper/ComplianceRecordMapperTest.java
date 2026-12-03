package com.cryptoswap.exchange.infrastructure.client.compliance.mapper;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecord;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ComplianceRecord;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ComplianceRecordMapperTest {

  private final ComplianceRecordMapper mapper = Mappers.getMapper(ComplianceRecordMapper.class);

  @Test
  void shouldMapARecordWithEachOfItsLists() {
    // when
    var actual = mapper.toDomain(ComplianceRecordFixtures.fullComplianceRecord(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(fullComplianceRecord(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldMapARecordWithNothingOnIt() {
    // when
    var actual = mapper.toDomain(ComplianceRecordFixtures.emptyComplianceRecord(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new ComplianceRecord(SOME_EXCHANGE_ID, List.of(), List.of(), List.of(), List.of()));
  }
}
