package com.cryptoswap.custody.application.controller.depositaddress.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddressPool;
import org.mapstruct.Mapper;

@Mapper
public interface DepositAddressApiMapper {

  Asset toAsset(AssetCode asset);

  DepositAddressResponse toResponse(DepositAddress depositAddress);

  DepositAddressPoolResponse toResponse(DepositAddressPool pool);
}
