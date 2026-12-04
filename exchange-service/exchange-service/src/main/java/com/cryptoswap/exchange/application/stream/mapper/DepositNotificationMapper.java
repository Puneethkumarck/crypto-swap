package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositNotified;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositNotified;
import java.util.Objects;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ValueMapping;

// custody-service's deposit notification as the domain takes it. Its contract marks no field as required, so a
// missing one fails here, in SeenDeposit or CryptoAmount (which refuses more decimals than the Asset has), and the
// record is dead-lettered at once.
@Mapper(imports = {CryptoAmount.class, Objects.class})
public interface DepositNotificationMapper {

  @ValueMapping(target = "USDT", source = "USDT_ERC20")
  @ValueMapping(target = "USDC", source = "USDC_ERC20")
  Asset toDomain(AssetCode asset);

  @Mapping(target = "deposit", source = "notification")
  DepositNotified toDomain(DepositNotification notification);

  @Mapping(target = "depositAddress", expression = "java(Objects.requireNonNull(notification.depositAddress(), "
    + "\"A deposit notification has no Deposit Address\"))")
  @Mapping(target = "deposit", source = "notification")
  UnassignedDepositNotified toUnassigned(DepositNotification notification);

  @Mapping(target = "amount", expression = "java(new CryptoAmount("
    + "Objects.requireNonNull(notification.amount(), \"A deposit notification has no amount\"), "
    + "toDomain(Objects.requireNonNull(notification.asset(), \"A deposit notification has no asset\"))))")
  SeenDeposit toSeenDeposit(DepositNotification notification);
}
