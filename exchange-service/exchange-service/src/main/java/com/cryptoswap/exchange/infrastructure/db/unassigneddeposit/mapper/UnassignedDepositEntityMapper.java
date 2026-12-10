package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositSummary;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.DepositReturn;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.PostingRetry;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.StatusHistory;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.DepositReturnJson;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.UnassignedDepositEntity;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.UnassignedDepositHistoryEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.UnassignedDepositPostingRetryEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.UnassignedDepositReturnOrderEmbeddable;
import com.cryptoswap.exchange.infrastructure.db.unassigneddeposit.UnassignedDepositViewEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(builder = @Builder(disableBuilder = true), imports = {BigDecimal.class, CryptoAmount.class, Objects.class})
public interface UnassignedDepositEntityMapper {

  @Mapping(target = "status", expression = "java(deposit.getCurrentState())")
  @Mapping(target = "depositKey", expression = "java(deposit.key())")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  UnassignedDepositEntity toEntity(UnassignedDeposit deposit);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(Objects.requireNonNull(entity.getAmount()), "
    + "Objects.requireNonNull(entity.getAsset())))")
  UnassignedDeposit toDomain(UnassignedDepositEntity entity);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(Objects.requireNonNull(row.getAmount()), "
    + "Objects.requireNonNull(row.getAsset())))")
  UnassignedDepositSummary toSummary(UnassignedDepositViewEntity row);

  UnassignedDepositHistoryEmbeddable toEmbeddable(StatusHistory history);

  @Mapping(target = "requestedBy", source = "operator.name")
  UnassignedDepositReturnOrderEmbeddable toEmbeddable(ReturnOrder order);

  @Mapping(target = "operator", source = "requestedBy")
  ReturnOrder toReturnOrder(UnassignedDepositReturnOrderEmbeddable row);

  @Mapping(target = "requestedBy", source = "operator.name")
  UnassignedDepositPostingRetryEmbeddable toEmbeddable(PostingRetry retry);

  @Mapping(target = "operator", source = "requestedBy")
  PostingRetry toPostingRetry(UnassignedDepositPostingRetryEmbeddable row);

  StatusHistory toStatusHistory(UnassignedDepositHistoryEmbeddable row);

  default @Nullable DepositReturnJson toJson(@Nullable DepositReturn depositReturn) {
    if (depositReturn == null) {
      return null;
    }
    var fee = depositReturn.networkFee();
    return new DepositReturnJson(depositReturn.attempt(), depositReturn.idempotencyKey(),
      depositReturn.destinationAddress(), depositReturn.reason(), depositReturn.requestedBy(),
      depositReturn.amount().toPlainString(), depositReturn.withheld().toPlainString(),
      depositReturn.amount().asset(), depositReturn.transactionHash(), fee == null ? null : fee.toPlainString(),
      fee == null ? null : fee.asset(), depositReturn.failureReason());
  }

  default @Nullable DepositReturn toDepositReturn(@Nullable DepositReturnJson json) {
    if (json == null) {
      return null;
    }
    var fee = json.networkFee() == null || json.networkFeeAsset() == null
      ? null
      : new CryptoAmount(new BigDecimal(json.networkFee()), json.networkFeeAsset());
    return new DepositReturn(json.attempt(), json.idempotencyKey(), json.destinationAddress(), json.reason(),
      json.requestedBy(), new CryptoAmount(new BigDecimal(json.amount()), json.asset()),
      new CryptoAmount(new BigDecimal(json.withheld()), json.asset()), json.transactionHash(), fee,
      json.failureReason());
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
