package com.cryptoswap.compliance.infrastructure.db.screening.mapper;

import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.screening.model.core.DepositScreening;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.infrastructure.db.screening.DepositScreeningEntity;
import java.math.BigDecimal;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface DepositScreeningEntityMapper {

  @Mapping(target = "asset", source = "transaction.amount.asset")
  @Mapping(target = "depositAddress", source = "transaction.depositAddress")
  @Mapping(target = "transactionHash", source = "transaction.transactionHash")
  @Mapping(target = "amount", source = "transaction.amount.value")
  DepositScreeningEntity toEntity(DepositScreening screening);

  // The column keeps 18 decimals; the amount comes back with only the digits it has.
  default DepositScreening toDomain(DepositScreeningEntity entity) {
    var amount = new CryptoAmount(normalised(Objects.requireNonNull(entity.getAmount(), "amount")),
      Objects.requireNonNull(entity.getAsset(), "asset"));
    return new DepositScreening(
      Objects.requireNonNull(entity.getId(), "id"),
      Objects.requireNonNull(entity.getPublicId(), "publicId"),
      Objects.requireNonNull(entity.getExchangeId(), "exchangeId"),
      Objects.requireNonNull(entity.getReference(), "reference"),
      new DepositTransaction(Objects.requireNonNull(entity.getDepositAddress(), "depositAddress"),
        Objects.requireNonNull(entity.getTransactionHash(), "transactionHash"), amount),
      Objects.requireNonNull(entity.getResult(), "result"),
      Objects.requireNonNull(entity.getDecision(), "decision"),
      Objects.requireNonNull(entity.getScreenedAt(), "screenedAt"));
  }

  private static BigDecimal normalised(BigDecimal value) {
    var stripped = value.stripTrailingZeros();
    return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
  }
}
