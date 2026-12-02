package com.cryptoswap.exchange.infrastructure.db.creationpause.mapper;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class CreationPauseEntityMapperTest {

  private final CreationPauseEntityMapper mapper = Mappers.getMapper(CreationPauseEntityMapper.class);

  @Test
  void shouldReadBackThePauseItWrote() {
    // given
    var pause = resumedCreation(BTC_ETH_SCOPE);

    // when
    var actual = mapper.toDomain(mapper.toEntity(pause));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(pause);
  }

  @Test
  void shouldStoreTheScopeByItsReferenceAndTheCurrentStatusBesideTheHistory() {
    // when
    var actual = List.of(mapper.toEntity(pausedCreation(CreationScope.ALL)), mapper.toEntity(
      resumedCreation(BTC_ETH_SCOPE)));

    // then
    assertThat(actual).extracting("scope", "status")
      .containsExactly(tuple("ALL", CreationPause.Status.PAUSED),
        tuple("BTC-ETH", CreationPause.Status.RESUMED));
  }
}
