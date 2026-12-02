package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.ValueMapping;

// custody-service's deposit notification as the domain takes it. Its contract marks no field as required, so a
// missing one fails here, in SeenDeposit or CryptoAmount (which refuses more decimals than the Asset has), and the
// record is dead-lettered at once.
@Mapper
public interface DepositNotificationMapper {

  @ValueMapping(target = "USDT", source = "USDT_ERC20")
  @ValueMapping(target = "USDC", source = "USDC_ERC20")
  Asset toDomain(AssetCode asset);

  default DepositNotified toDomain(DepositNotification notification) {
    var amount = new CryptoAmount(required(notification.amount(), "amount"),
      toDomain(required(notification.asset(), "asset")));
    return new DepositNotified(notification.exchangeId(), new SeenDeposit(
      required(notification.transferId(), "transferId"), required(notification.transactionHash(), "transactionHash"),
      amount, notification.confirmations()));
  }

  private static <T> T required(@Nullable T value, String field) {
    return Objects.requireNonNull(value, () -> "A deposit notification has no " + field);
  }
}
