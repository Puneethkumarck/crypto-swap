package com.cryptoswap.custody.infrastructure.db.transfer.mapper;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.common.model.UserDetails;
import com.cryptoswap.custody.domain.transfer.model.core.StatusHistory;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.infrastructure.db.transfer.TransferEntity;
import com.cryptoswap.custody.infrastructure.db.transfer.TransferStatusHistoryEmbeddable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The domain record's builder is package-private; MapStruct uses its canonical constructor. Each
// amount is stored as its value and Asset in two columns, with the column's 18 decimals, and read
// back without the trailing zeros. The status column holds the current state; reading back, the
// history alone gives it.
@Mapper(builder = @Builder(disableBuilder = true))
public interface TransferEntityMapper {

  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  @Mapping(target = "networkFee", source = "networkFee.value")
  @Mapping(target = "networkFeeAsset", source = "networkFee.asset")
  @Mapping(target = "status", expression = "java(transfer.getCurrentState())")
  TransferEntity toEntity(Transfer transfer);

  @Mapping(target = "amount", expression = "java(toAmount(entity.getAmount(), entity.getAsset()))")
  @Mapping(target = "networkFee", expression = "java(toFee(entity.getNetworkFee(), entity.getNetworkFeeAsset()))")
  Transfer toDomain(TransferEntity entity);

  TransferStatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(TransferStatusHistoryEmbeddable row);

  default CryptoAmount toAmount(@Nullable BigDecimal stored, @Nullable Asset asset) {
    var known = Objects.requireNonNull(asset, "asset");
    var value = Objects.requireNonNull(stored, "amount");
    return CryptoAmount.ofBaseUnits(value.setScale(known.decimals()).unscaledValue(), known);
  }

  default @Nullable CryptoAmount toFee(@Nullable BigDecimal stored, @Nullable Asset asset) {
    return stored == null || asset == null ? null : toAmount(stored, asset);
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
