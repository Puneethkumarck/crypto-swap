package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositDropped;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositDropped;
import java.util.Objects;
import org.mapstruct.Mapper;

@Mapper
public interface DepositDroppedMapper {

  default UnassignedDepositDropped toUnassigned(DepositDroppedNotification notification) {
    var asset = Objects.requireNonNull(notification.asset(), "A deposit drop has no asset");
    return new UnassignedDepositDropped(
      Objects.requireNonNull(notification.depositAddress(), "A deposit drop has no Deposit Address"),
      new SeenDeposit(Objects.requireNonNull(notification.transferId(), "A deposit drop has no transfer ID"),
        Objects.requireNonNull(notification.transactionHash(), "A deposit drop has no transaction hash"),
        new CryptoAmount(Objects.requireNonNull(notification.amount(), "A deposit drop has no amount"),
          toAsset(asset)),
        0));
  }

  default Asset toAsset(AssetCode asset) {
    return switch (asset) {
      case BTC -> Asset.BTC;
      case ETH -> Asset.ETH;
      case USDT_ERC20 -> Asset.USDT;
      case USDC_ERC20 -> Asset.USDC;
    };
  }

  DepositDropped toDomain(DepositDroppedNotification notification);
}
