package com.cryptoswap.venue.infrastructure.db.depositwatch.mapper;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.infrastructure.db.depositwatch.DepositWatchEntity;
import java.util.Objects;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The domain record's builder is package-private; MapStruct uses its canonical constructor. The
// credited amount is stored as a number; its Asset is the watch's.
@Mapper(builder = @Builder(disableBuilder = true), imports = {CryptoAmount.class, Objects.class})
public interface DepositWatchEntityMapper {

  @Mapping(target = "creditedAmount", expression = "java(watch.creditedAmount() == null ? null : watch.creditedAmount().value())")
  DepositWatchEntity toEntity(DepositWatch watch);

  // A one-argument method that returns the record looks like a fluent setter to MapStruct.
  @Mapping(target = "creditedAmount", expression = "java(entity.getCreditedAmount() == null ? null : new CryptoAmount(entity.getCreditedAmount(), Objects.requireNonNull(entity.getAsset())))")
  @Mapping(target = "recordFailedCheck", ignore = true)
  DepositWatch toDomain(DepositWatchEntity entity);
}
