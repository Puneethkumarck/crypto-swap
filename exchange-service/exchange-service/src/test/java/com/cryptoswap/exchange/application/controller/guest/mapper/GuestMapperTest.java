package com.cryptoswap.exchange.application.controller.guest.mapper;

import static com.cryptoswap.exchange.api.model.GuestFixtures.ASSETS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_LIMITS_RESPONSE;
import static com.cryptoswap.exchange.api.model.GuestFixtures.BTC_ETH_SEND_ESTIMATE_RESPONSE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class GuestMapperTest {

  private final GuestMapper mapper = Mappers.getMapper(GuestMapper.class);

  @Test
  void shouldMapEveryAssetWithItsNetworkAndDecimals() {
    // when
    var actual = Arrays.stream(Asset.values()).map(mapper::toAssetResponse).toList();

    // then
    assertThat(actual).isEqualTo(ASSETS_RESPONSE);
  }

  @Test
  void shouldMapAPair() {
    // when
    var actual = mapper.toResponse(BTC_ETH);

    // then
    assertThat(actual).isEqualTo(new PairResponse(com.cryptoswap.exchange.api.model.Asset.BTC,
      com.cryptoswap.exchange.api.model.Asset.ETH));
  }

  @Test
  void shouldMapThePairsLimits() {
    // when
    var actual = mapper.toResponse(BTC_ETH, BTC_ETH_LIMITS);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS_RESPONSE);
  }

  @Test
  void shouldMapAnEstimate() {
    // given
    var estimate = new Estimate(BTC_ETH, Side.SEND, cryptoAmount("0.5", Asset.BTC), cryptoAmount("9.93905", Asset.ETH),
      BTC_ETH_LIMITS);

    // when
    var actual = mapper.toResponse(estimate);

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE_RESPONSE);
  }

  // A value without trailing zeros, such as 6000, is written in full, never as 6E+3.
  @Test
  void shouldWriteAnAmountWithoutAnExponent() {
    // when
    var actual = mapper.toResponse(new com.cryptoswap.exchange.domain.common.model.CryptoAmount(
      new BigDecimal("6000.000"), Asset.USDT));

    // then
    assertThat(actual).isEqualTo(new CryptoAmountResponse("6000", com.cryptoswap.exchange.api.model.Asset.USDT));
  }

  @Test
  void shouldMapTheRequestsAssetAndSide() {
    // then
    assertThat(mapper.toDomain(com.cryptoswap.exchange.api.model.Asset.USDC)).isEqualTo(Asset.USDC);
    assertThat(mapper.toDomain(com.cryptoswap.exchange.api.model.Side.RECEIVE)).isEqualTo(Side.RECEIVE);
  }
}
