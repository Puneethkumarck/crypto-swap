package com.cryptoswap.exchange.infrastructure.db.creationpause.mapper;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.PausedCreation;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.core.StatusHistory;
import com.cryptoswap.exchange.infrastructure.db.creationpause.CreationPauseEntity;
import com.cryptoswap.exchange.infrastructure.db.creationpause.CreationPauseViewEntity;
import com.cryptoswap.exchange.infrastructure.db.creationpause.StatusHistoryEmbeddable;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The pause's builder is package-private; MapStruct uses its canonical constructor. The scope is stored
// as its reference; the status column holds the current status, and reading back, the history alone
// gives it.
@Mapper(builder = @Builder(disableBuilder = true))
public interface CreationPauseEntityMapper {

  @Mapping(target = "status", expression = "java(pause.getCurrentState())")
  CreationPauseEntity toEntity(CreationPause pause);

  CreationPause toDomain(CreationPauseEntity entity);

  PausedCreation toPausedCreation(CreationPauseViewEntity row);

  StatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(StatusHistoryEmbeddable row);

  default String toReference(CreationScope scope) {
    return scope.reference();
  }

  default CreationScope toScope(String reference) {
    return CreationScope.parse(reference);
  }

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
