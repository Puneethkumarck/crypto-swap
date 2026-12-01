package com.cryptoswap.custody.infrastructure.db.depositaddress.mapper;

import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.infrastructure.db.depositaddress.DepositAddressEntity;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;

// The domain record's builder is package-private; MapStruct uses its canonical constructor.
@Mapper(builder = @Builder(disableBuilder = true))
public interface DepositAddressEntityMapper {

  DepositAddressEntity toEntity(DepositAddress depositAddress);

  DepositAddress toDomain(DepositAddressEntity entity);
}
