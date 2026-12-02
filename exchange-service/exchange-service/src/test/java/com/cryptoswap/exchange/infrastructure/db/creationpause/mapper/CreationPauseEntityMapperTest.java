package com.cryptoswap.exchange.infrastructure.db.creationpause.mapper;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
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
  void shouldStoreAllPairsAsAllAndAPauseAsPaused() {
    // given
    var pause = pausedCreation(CreationScope.ALL);

    // when
    var actual = mapper.toEntity(pause);

    // then
    assertThat(actual).extracting("scope", "status").containsExactly("ALL", CreationPause.Status.PAUSED);
  }

  @Test
  void shouldStoreAPairByItsReferenceAndTheCurrentStatusBesideTheHistory() {
    // given
    var pause = resumedCreation(BTC_ETH_SCOPE);

    // when
    var actual = mapper.toEntity(pause);

    // then
    assertThat(actual).extracting("scope", "status").containsExactly("BTC-ETH", CreationPause.Status.RESUMED);
  }
}
