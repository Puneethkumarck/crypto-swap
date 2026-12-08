package com.cryptoswap.custody.infrastructure.db.depositaddress.mapper;

import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.infrastructure.db.depositaddress.DepositAddressEntity;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;

@Mapper(builder = @Builder(disableBuilder = true))
public interface DepositAddressEntityMapper {

  DepositAddressEntity toEntity(DepositAddress depositAddress);

  DepositAddress toDomain(DepositAddressEntity entity);
}
