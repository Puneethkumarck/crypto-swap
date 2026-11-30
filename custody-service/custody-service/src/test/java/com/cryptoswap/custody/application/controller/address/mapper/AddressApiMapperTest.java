package com.cryptoswap.custody.application.controller.address.mapper;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.domain.address.AddressValidation;
import com.cryptoswap.custody.domain.common.model.Asset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class AddressApiMapperTest {

  private final AddressApiMapper mapper = Mappers.getMapper(AddressApiMapper.class);

  @ParameterizedTest
  @EnumSource(AssetCode.class)
  void shouldMapEveryAssetCodeToTheAssetOfTheSameName(AssetCode code) {
    // when
    var asset = mapper.toAsset(code);

    // then
    assertThat(asset).isEqualTo(Asset.valueOf(code.name()));
  }

  @Test
  void shouldMapAValidAnswer() {
    // given
    var validation = AddressValidation.valid(Asset.USDC_ERC20, SOME_ETH_ADDRESS);
    var expected = new AddressValidationResponse(AssetCode.USDC_ERC20, SOME_ETH_ADDRESS, true, null, null);

    // when
    var response = mapper.toResponse(validation);

    // then
    assertThat(response).isEqualTo(expected);
  }

  @Test
  void shouldMapARefusalWithItsReasonAndMessage() {
    // given
    var validation = AddressValidation.refused(Asset.BTC, SOME_BTC_LEGACY_ADDRESS,
      com.cryptoswap.custody.domain.address.AddressRefusalReason.NOT_VALID_ON_NETWORK, "Not valid.");
    var expected = new AddressValidationResponse(AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS, false,
      AddressRefusalReason.NOT_VALID_ON_NETWORK, "Not valid.");

    // when
    var response = mapper.toResponse(validation);

    // then
    assertThat(response).isEqualTo(expected);
  }
}
