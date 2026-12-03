package com.cryptoswap.custody.infrastructure.db.deposit.mapper;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.UserDetails;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.deposit.model.core.StatusHistory;
import com.cryptoswap.custody.infrastructure.db.deposit.DepositEntity;
import com.cryptoswap.custody.infrastructure.db.deposit.DepositStatusHistoryEmbeddable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The domain record's builder is package-private; MapStruct uses its canonical constructor. The
// amount is stored as its value and Asset in two columns; the value is stored with the column's 18
// decimals and read back without the trailing zeros. The status column holds the current state, and
// reading back, the history alone gives it.
@Mapper(builder = @Builder(disableBuilder = true))
public interface DepositEntityMapper {

  @Mapping(target = "amount", source = "amount.value")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "status", expression = "java(deposit.getCurrentState())")
  DepositEntity toEntity(Deposit deposit);

  @Mapping(target = "amount", expression = "java(toAmount(entity.getAmount(), entity.getAsset()))")
  Deposit toDomain(DepositEntity entity);

  DepositStatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(DepositStatusHistoryEmbeddable row);

  default CryptoAmount toAmount(@Nullable BigDecimal stored, @Nullable Asset asset) {
    var known = Objects.requireNonNull(asset, "asset");
    var value = Objects.requireNonNull(stored, "amount");
    return CryptoAmount.ofBaseUnits(value.setScale(known.decimals()).unscaledValue(), known);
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
