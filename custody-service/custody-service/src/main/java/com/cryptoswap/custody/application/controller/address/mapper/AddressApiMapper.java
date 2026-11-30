package com.cryptoswap.custody.application.controller.address.mapper;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.domain.address.AddressValidation;
import com.cryptoswap.custody.domain.common.model.Asset;
import org.mapstruct.Mapper;

@Mapper
public interface AddressApiMapper {

  Asset toAsset(AssetCode asset);

  AddressValidationResponse toResponse(AddressValidation validation);
}
