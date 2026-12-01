package com.cryptoswap.venue.infrastructure.db.venueorder.mapper;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.completedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.failedOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.newOrder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class VenueOrderEntityMapperTest {

  private final VenueOrderEntityMapper mapper = Mappers.getMapper(VenueOrderEntityMapper.class);

  static Stream<VenueOrder> orders() {
    return Stream.of(newOrder(), completedOrder(), failedOrder());
  }

  @ParameterizedTest
  @MethodSource("orders")
  void shouldReadBackTheOrderItStored(VenueOrder order) {
    // given
    var entity = mapper.toEntity(order);

    // when
    var read = mapper.toDomain(entity);

    // then
    assertThat(read).usingRecursiveComparison().isEqualTo(order);
  }

  @ParameterizedTest
  @MethodSource("orders")
  void shouldStoreTheCurrentStatusInItsColumn(VenueOrder order) {
    // when
    var entity = mapper.toEntity(order);

    // then
    assertThat(entity.getStatus()).isEqualTo(order.getCurrentState());
  }
}
