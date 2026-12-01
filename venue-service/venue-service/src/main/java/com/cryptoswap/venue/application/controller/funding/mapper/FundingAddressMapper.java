package com.cryptoswap.venue.application.controller.funding.mapper;

import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;
import org.mapstruct.Mapper;

@Mapper
public interface FundingAddressMapper {

  Asset toDomain(com.cryptoswap.venue.api.model.Asset asset);

  FundingAddressResponse toResponse(FundingAddress address);
}
