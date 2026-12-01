package com.cryptoswap.custody.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The consumed contracts to their domain requests. An amount with more decimal places than its
// Asset, or a request whose fields do not fit its purpose, throws while mapping, which dead-letters
// the record.
@Mapper
public interface TransferCommandMapper {

  @Mapping(target = "amount", expression = "java(toAmount(command))")
  RequestTransfer toDomain(RequestTransferCommand command);

  ReleaseDepositAddress toDomain(ReleaseDepositAddressCommand command);

  Asset toAsset(AssetCode asset);

  default CryptoAmount toAmount(RequestTransferCommand command) {
    return new CryptoAmount(command.amount(), toAsset(command.asset()));
  }
}
