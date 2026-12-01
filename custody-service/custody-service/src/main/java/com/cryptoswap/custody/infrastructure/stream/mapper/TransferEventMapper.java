package com.cryptoswap.custody.infrastructure.stream.mapper;

import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// The transfer result to its contract in custody-service-api; a domain record is never serialised.
@Mapper
public interface TransferEventMapper {

  @Mapping(target = "transferId", source = "publicId")
  @Mapping(target = "asset", source = "amount.asset")
  @Mapping(target = "amount", source = "amount.value")
  @Mapping(target = "networkFee", source = "networkFee.value")
  @Mapping(target = "networkFeeAsset", source = "networkFee.asset")
  @Mapping(target = "outcome", source = "completed")
  TransferSettledEvent toEvent(TransferSettled event);

  default TransferOutcome toOutcome(boolean completed) {
    return completed ? TransferOutcome.COMPLETED : TransferOutcome.FAILED;
  }
}
