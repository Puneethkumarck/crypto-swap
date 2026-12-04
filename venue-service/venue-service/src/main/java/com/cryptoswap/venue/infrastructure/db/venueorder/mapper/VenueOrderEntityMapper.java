package com.cryptoswap.venue.infrastructure.db.venueorder.mapper;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.venueorder.model.core.StatusHistory;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.infrastructure.db.venueorder.VenueOrderEntity;
import com.cryptoswap.venue.infrastructure.db.venueorder.VenueOrderStatusHistoryEmbeddable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The domain record's builder is package-private; MapStruct uses its canonical constructor. Amounts
// are stored as numbers: amount, sold and the tradable remainder in the send Asset, proceeds and the
// fee in the receive Asset. The status column holds the order's current state; reading back, the
// history alone gives it.
@Mapper(builder = @Builder(disableBuilder = true), imports = {Objects.class})
public interface VenueOrderEntityMapper {

  @Mapping(target = "sendAsset", expression = "java(order.sendAsset())")
  @Mapping(target = "amount", expression = "java(order.amount().value())")
  @Mapping(target = "sold", expression = "java(valueOf(order.sold()))")
  @Mapping(target = "proceeds", expression = "java(valueOf(order.proceeds()))")
  @Mapping(target = "venueFee", expression = "java(valueOf(order.venueFee()))")
  @Mapping(target = "tradableRemainder", expression = "java(valueOf(order.tradableRemainder()))")
  @Mapping(target = "status", expression = "java(order.getCurrentState())")
  VenueOrderEntity toEntity(VenueOrder order);

  @Mapping(target = "amount", expression = "java(amountOf(entity.getAmount(), entity.getSendAsset()))")
  @Mapping(target = "sold", expression = "java(optionalAmountOf(entity.getSold(), entity.getSendAsset()))")
  @Mapping(target = "proceeds", expression = "java(optionalAmountOf(entity.getProceeds(), entity.getReceiveAsset()))")
  @Mapping(target = "venueFee", expression = "java(optionalAmountOf(entity.getVenueFee(), entity.getReceiveAsset()))")
  @Mapping(target = "tradableRemainder", expression = "java(optionalAmountOf(entity.getTradableRemainder(), entity.getSendAsset()))")
  VenueOrder toDomain(VenueOrderEntity entity);

  VenueOrderStatusHistoryEmbeddable toEmbeddable(StatusHistory history);

  StatusHistory toStatusHistory(VenueOrderStatusHistoryEmbeddable row);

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
