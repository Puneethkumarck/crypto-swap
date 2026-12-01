package com.cryptoswap.custody.infrastructure.db.depositaddress.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.freeAddress;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mapstruct.factory.Mappers;

class DepositAddressEntityMapperTest {

  private final DepositAddressEntityMapper mapper = Mappers.getMapper(DepositAddressEntityMapper.class);

  @Test
  void shouldCopyEveryFieldToTheEntity() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);

    // when
    var entity = mapper.toEntity(held);

    // then
    assertThat(entity).usingRecursiveComparison().isEqualTo(held);
  }

  @ParameterizedTest
  @MethodSource("addresses")
  void shouldReadBackWhatItWrote(DepositAddress depositAddress) {
    // when
    var roundTrip = mapper.toDomain(mapper.toEntity(depositAddress));

    // then
    assertThat(roundTrip).isEqualTo(depositAddress);
  }

  private static Stream<DepositAddress> addresses() {
    return Stream.of(
      freeAddress(Asset.BTC, SOME_BTC_LEGACY_ADDRESS),
      heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID));
  }
}
