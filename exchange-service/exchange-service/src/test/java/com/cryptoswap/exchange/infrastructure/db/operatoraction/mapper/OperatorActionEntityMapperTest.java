package com.cryptoswap.exchange.infrastructure.db.operatoraction.mapper;

import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_OPERATOR_ACTION;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.infrastructure.db.operatoraction.OperatorActionEntity;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class OperatorActionEntityMapperTest {

  private final OperatorActionEntityMapper mapper = Mappers.getMapper(OperatorActionEntityMapper.class);

  @Test
  void shouldWriteTheSubjectAsTypeAndReferenceAndTheOperatorByName() {
    // when
    var actual = mapper.toEntity(SOME_OPERATOR_ACTION);

    // then
    var expected = new OperatorActionEntity();
    expected.setId(SOME_OPERATOR_ACTION.id());
    expected.setPublicId(SOME_OPERATOR_ACTION.publicId());
    expected.setOperator("ops-alice");
    expected.setAction(OperatorActionType.PAUSE_CREATION);
    expected.setSubjectType(SubjectType.CREATION);
    expected.setSubject("BTC-ETH");
    expected.setReason("Venue outage");
    expected.setActedAt(SOME_OPERATOR_ACTION.actedAt());
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldReadBackTheActionItWrote() {
    // when
    var actual = mapper.toDomain(mapper.toEntity(SOME_OPERATOR_ACTION));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_OPERATOR_ACTION);
  }
}
