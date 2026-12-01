package com.cryptoswap.venue.infrastructure.db.depositwatch.mapper;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.StatusHistory;
import com.cryptoswap.venue.infrastructure.db.depositwatch.DepositWatchEntity;
import com.cryptoswap.venue.infrastructure.db.depositwatch.StatusHistoryEmbeddable;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The domain record's builder is package-private; MapStruct uses its canonical constructor. The
// credited amount is stored as a number; its Asset is the watch's. The status column holds the
// watch's current state; reading back, the history alone gives it.
@Mapper(builder = @Builder(disableBuilder = true), imports = {CryptoAmount.class, Objects.class})
public interface DepositWatchEntityMapper {

  @Mapping(target = "creditedAmount", expression = "java(watch.creditedAmount() == null ? null : watch.creditedAmount().value())")
  @Mapping(target = "status", expression = "java(watch.getCurrentState())")
  DepositWatchEntity toEntity(DepositWatch watch);

  @Mapping(target = "creditedAmount", expression = "java(entity.getCreditedAmount() == null ? null : new CryptoAmount(entity.getCreditedAmount(), Objects.requireNonNull(entity.getAsset())))")
  DepositWatch toDomain(DepositWatchEntity entity);

  StatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(StatusHistoryEmbeddable row);

  default Instant toInstant(ZonedDateTime changedAt) {
    return changedAt.toInstant();
  }

  default ZonedDateTime toUtc(Instant changedAt) {
    return changedAt.atZone(ZoneOffset.UTC);
  }

  default String toName(UserDetails changedBy) {
    return changedBy.name();
  }

  default UserDetails toUserDetails(String name) {
    return new UserDetails(name);
  }
}
