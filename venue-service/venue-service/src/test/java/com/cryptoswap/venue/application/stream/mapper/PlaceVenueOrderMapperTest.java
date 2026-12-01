package com.cryptoswap.venue.application.stream.mapper;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.SELL_ETH_FOR_USDT_COMMAND;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.placeVenueOrderCommandBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class PlaceVenueOrderMapperTest {

  private final PlaceVenueOrderMapper mapper = Mappers.getMapper(PlaceVenueOrderMapper.class);

  @Test
  void shouldMapTheCommandToARequestForTheAmountInTheSendAsset() {
    // when
    var request = mapper.toDomain(SELL_ETH_FOR_USDT_COMMAND);

    // then
    assertThat(request).isEqualTo(new PlaceVenueOrder(SELL_ETH_FOR_USDT_COMMAND.exchangeId(),
      SELL_ETH_FOR_USDT_COMMAND.idempotencyReference(), new CryptoAmount(new BigDecimal("0.5"), Asset.ETH),
      Asset.USDT));
  }

  @Test
  void shouldRefuseAnAmountFinerThanItsAsset() {
    // given
    var command = placeVenueOrderCommandBuilder().sendAsset(com.cryptoswap.venue.api.model.Asset.USDT)
      .amount(new BigDecimal("10.1234567")).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(command))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDT has 6 decimals, got 10.1234567");
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSides() {
    // given
    var command = placeVenueOrderCommandBuilder().receiveAsset(com.cryptoswap.venue.api.model.Asset.ETH).build();

    // when / then
    assertThatThrownBy(() -> mapper.toDomain(command))
      .isInstanceOf(UnsupportedPairException.class)
      .hasMessage("A pair needs two different Assets, got ETH and ETH");
  }
}
