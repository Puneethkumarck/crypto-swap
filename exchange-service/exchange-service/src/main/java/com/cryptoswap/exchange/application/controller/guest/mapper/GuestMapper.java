package com.cryptoswap.exchange.application.controller.guest.mapper;

import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.Network;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import com.cryptoswap.exchange.domain.estimate.model.core.Limits;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import java.math.BigDecimal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface GuestMapper {

  Asset toDomain(com.cryptoswap.exchange.api.model.Asset asset);

  Side toDomain(com.cryptoswap.exchange.api.model.Side side);

  com.cryptoswap.exchange.api.model.Asset toResponse(Asset asset);

  com.cryptoswap.exchange.api.model.Network toResponse(Network network);

  PairResponse toResponse(Pair pair);

  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  @Mapping(target = "minimum", source = "limits.minimum")
  @Mapping(target = "maximum", source = "limits.maximum")
  LimitsResponse toResponse(Pair pair, Limits limits);

  @Mapping(target = "send", source = "pair.send")
  @Mapping(target = "receive", source = "pair.receive")
  @Mapping(target = "sendAmount", source = "send")
  @Mapping(target = "receiveAmount", source = "receive")
  @Mapping(target = "minimum", source = "limits.minimum")
  @Mapping(target = "maximum", source = "limits.maximum")
  EstimateResponse toResponse(Estimate estimate);

  // An Asset's network and decimals are read through its own accessors, which are not bean getters.
  @Mapping(target = "asset", source = "asset")
  @Mapping(target = "network", expression = "java(toResponse(asset.network()))")
  @Mapping(target = "decimals", expression = "java(asset.decimals())")
  AssetResponse toAssetResponse(Asset asset);

  CryptoAmountResponse toResponse(CryptoAmount amount);

  // MapStruct's own conversion uses toString(), which writes 6000 without trailing zeros as 6E+3.
  default String toDecimalString(BigDecimal value) {
    return value.toPlainString();
  }
}
