package com.cryptoswap.custody.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The consumed transfer request to its domain request. An amount with more decimal places than its
// Asset, or a request whose fields do not fit its purpose, throws while mapping, which dead-letters
// the record.
@Mapper
public interface TransferCommandMapper {

  @Mapping(target = "amount", expression = "java(toAmount(command))")
  RequestTransfer toDomain(RequestTransferCommand command);

  Asset toAsset(AssetCode asset);

  default CryptoAmount toAmount(RequestTransferCommand command) {
    return new CryptoAmount(command.amount(), toAsset(command.asset()));
  }
}
