package com.cryptoswap.custody.application.controller.networkfee.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.NetworkFeeEstimate;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface NetworkFeeApiMapper {

  Asset toAsset(AssetCode asset);

  @Mapping(target = "feeAsset", source = "fee.asset")
  @Mapping(target = "fee", source = "fee.value")
  NetworkFeeResponse toResponse(NetworkFeeEstimate estimate);
}
