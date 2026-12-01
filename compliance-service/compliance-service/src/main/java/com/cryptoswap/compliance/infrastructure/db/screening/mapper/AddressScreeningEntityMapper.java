package com.cryptoswap.compliance.infrastructure.db.screening.mapper;

import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.infrastructure.db.screening.AddressScreeningEntity;
import org.mapstruct.Mapper;

@Mapper
public interface AddressScreeningEntityMapper {

  AddressScreeningEntity toEntity(AddressScreening screening);

  AddressScreening toDomain(AddressScreeningEntity entity);
}
