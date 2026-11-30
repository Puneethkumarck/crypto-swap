package com.cryptoswap.custody.application.controller.depositaddress.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.heldAddress;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddressPool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class DepositAddressApiMapperTest {

  private final DepositAddressApiMapper mapper = Mappers.getMapper(DepositAddressApiMapper.class);

  @ParameterizedTest
  @EnumSource(AssetCode.class)
  void shouldMapEveryAssetCodeToTheAssetOfTheSameName(AssetCode code) {
    // when
    var asset = mapper.toAsset(code);

    // then
    assertThat(asset).isEqualTo(Asset.valueOf(code.name()));
  }

  @Test
  void shouldMapAHeldAddressToTheExchangeAssetAndAddress() {
    // given
    var held = heldAddress(Asset.ETH, SOME_ETH_ADDRESS, SOME_EXCHANGE_ID);
    var expected = new DepositAddressResponse(SOME_EXCHANGE_ID, AssetCode.ETH, SOME_ETH_ADDRESS);

    // when
    var response = mapper.toResponse(held);

    // then
    assertThat(response).isEqualTo(expected);
  }

  @Test
  void shouldMapAPool() {
    // given
    var pool = DepositAddressPool.of(Asset.USDT_ERC20, 3, 1);
    var expected = new DepositAddressPoolResponse(AssetCode.USDT_ERC20, 3, 2);

    // when
    var response = mapper.toResponse(pool);

    // then
    assertThat(response).isEqualTo(expected);
  }
}
