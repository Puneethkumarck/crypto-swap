package com.cryptoswap.exchange.infrastructure.db.writeoff.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffSummary;
import com.cryptoswap.exchange.domain.writeoff.model.core.StatusHistory;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffOrder;
import com.cryptoswap.exchange.infrastructure.db.writeoff.WriteOffEntity;
import com.cryptoswap.exchange.infrastructure.db.writeoff.WriteOffHistoryEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.writeoff.WriteOffOrderEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.writeoff.WriteOffViewEntity;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(builder = @Builder(disableBuilder = true), imports = {CryptoAmount.class, Objects.class})
public interface WriteOffEntityMapper {

  @Mapping(target = "status", expression = "java(writeOff.getCurrentState())")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  WriteOffEntity toEntity(WriteOff writeOff);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(Objects.requireNonNull(entity.getAmount()), "
    + "Objects.requireNonNull(entity.getAsset())))")
  WriteOff toDomain(WriteOffEntity entity);

  WriteOffHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(WriteOffHistoryEmbeddable row);

  @Mapping(target = "requestedBy", source = "operator.name")
  WriteOffOrderEmbeddable toEmbeddable(WriteOffOrder order);

  @Mapping(target = "operator", source = "requestedBy")
  WriteOffOrder toOrder(WriteOffOrderEmbeddable row);

  default WriteOffSummary toSummary(WriteOffViewEntity row) {
    var publicId = Objects.requireNonNull(row.getPublicId(), "publicId");
    var status = Objects.requireNonNull(row.getStatus(), "status");
    var amount = new CryptoAmount(Objects.requireNonNull(row.getAmount(), "amount"),
      Objects.requireNonNull(row.getAsset(), "asset"));
    var credited = Objects.requireNonNull(row.getCreditedAccount(), "creditedAccount");
    return new WriteOffSummary(publicId, row.getExchangeId(), row.getDepositAddress(), amount,
      Objects.requireNonNull(row.getReason(), "reason"), Objects.requireNonNull(row.getOrigin(), "origin"),
      WriteOff.entriesOf(amount, credited),
      status, WriteOff.sentReferenceOf(publicId, status, row.getPostingRetries()).orElse(null),
      Objects.requireNonNull(row.getCreatedAt(), "createdAt"),
      Objects.requireNonNull(row.getStatusChangedAt(), "statusChangedAt"));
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
