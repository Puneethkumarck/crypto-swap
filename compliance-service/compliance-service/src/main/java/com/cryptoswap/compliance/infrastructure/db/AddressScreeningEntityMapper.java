package com.cryptoswap.compliance.infrastructure.db;

import com.cryptoswap.compliance.domain.screening.AddressScreening;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
interface AddressScreeningEntityMapper {

  @Mapping(target = "id", ignore = true)
  AddressScreeningEntity toEntity(AddressScreening screening);

  AddressScreening toDomain(AddressScreeningEntity entity);
}
