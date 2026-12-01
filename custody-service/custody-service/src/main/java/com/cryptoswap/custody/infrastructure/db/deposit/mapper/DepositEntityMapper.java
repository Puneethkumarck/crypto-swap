package com.cryptoswap.custody.infrastructure.db.deposit.mapper;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.infrastructure.db.deposit.DepositEntity;
import java.math.BigDecimal;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The amount is stored as its value and Asset in two columns; the value is stored with the
// column's 18 decimals and read back without the trailing zeros.
@Mapper
public interface DepositEntityMapper {

  @Mapping(target = "amount", source = "amount.value")
  @Mapping(target = "asset", source = "amount.asset")
  DepositEntity toEntity(Deposit deposit);

  default Deposit toDomain(DepositEntity entity) {
    var amount = new CryptoAmount(withoutTrailingZeros(Objects.requireNonNull(entity.getAmount(), "amount")),
      Objects.requireNonNull(entity.getAsset(), "asset"));
    return new Deposit(Objects.requireNonNull(entity.getId(), "id"),
      Objects.requireNonNull(entity.getTransferId(), "transferId"),
      Objects.requireNonNull(entity.getAddress(), "address"), entity.getExchangeId(), amount,
      Objects.requireNonNull(entity.getTransactionHash(), "transactionHash"), entity.getConfirmations(),
      Objects.requireNonNull(entity.getFirstSeenAt(), "firstSeenAt"),
      Objects.requireNonNull(entity.getUpdatedAt(), "updatedAt"), entity.getVersion());
  }

  // 1.500000000000000000 is 1.5, and 1000.000000000000000000 is 1000, not 1E+3.
  private static BigDecimal withoutTrailingZeros(BigDecimal value) {
    var stripped = value.stripTrailingZeros();
    return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
  }
}
