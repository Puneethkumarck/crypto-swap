package com.cryptoswap.venue.infrastructure.db.withdrawal.mapper;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.withdrawal.model.core.StatusHistory;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.infrastructure.db.withdrawal.WithdrawalEntity;
import com.cryptoswap.venue.infrastructure.db.withdrawal.WithdrawalStatusHistoryEmbeddable;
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
// amount and the fee are stored as numbers in the withdrawal's Asset. The status column holds the
// withdrawal's current state; reading back, the history alone gives it.
@Mapper(builder = @Builder(disableBuilder = true), imports = {Objects.class})
public interface WithdrawalEntityMapper {

  @Mapping(target = "asset", expression = "java(withdrawal.amount().asset())")
  @Mapping(target = "amount", expression = "java(withdrawal.amount().value())")
  @Mapping(target = "fee", expression = "java(valueOf(withdrawal.fee()))")
  @Mapping(target = "status", expression = "java(withdrawal.getCurrentState())")
  WithdrawalEntity toEntity(Withdrawal withdrawal);

  @Mapping(target = "amount", expression = "java(amountOf(entity.getAmount(), entity.getAsset()))")
  @Mapping(target = "fee", expression = "java(optionalAmountOf(entity.getFee(), entity.getAsset()))")
  Withdrawal toDomain(WithdrawalEntity entity);

  WithdrawalStatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(WithdrawalStatusHistoryEmbeddable row);

  default @Nullable BigDecimal valueOf(@Nullable CryptoAmount amount) {
    return amount == null ? null : amount.value();
  }

  default CryptoAmount amountOf(@Nullable BigDecimal value, @Nullable Asset asset) {
    return new CryptoAmount(Objects.requireNonNull(value, "amount"), Objects.requireNonNull(asset, "asset"));
  }

  default @Nullable CryptoAmount optionalAmountOf(@Nullable BigDecimal value, @Nullable Asset asset) {
    return value == null ? null : amountOf(value, asset);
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
