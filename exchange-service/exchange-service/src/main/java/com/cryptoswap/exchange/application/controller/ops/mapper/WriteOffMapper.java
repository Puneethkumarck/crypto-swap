package com.cryptoswap.exchange.application.controller.ops.mapper;

import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.WriteOffOrderRequest;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.writeoff.model.WriteOffSummary;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffOrder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface WriteOffMapper {

  @Mapping(target = "id", source = "publicId")
  WriteOffResponse toResponse(WriteOffSummary summary);

  @Mapping(target = "id", source = "publicId")
  @Mapping(target = "entries", expression = "java(writeOff.entries().stream().map(this::toResponse).toList())")
  @Mapping(target = "status", expression = "java(toStatus(writeOff.getCurrentState()))")
  @Mapping(target = "postingReference", expression = "java(WriteOff.sentReferenceOf(writeOff.publicId(), "
    + "writeOff.getCurrentState(), writeOff.postingRetries()).orElse(null))")
  @Mapping(target = "statusChangedAt", expression = "java(writeOff.statusHistory().getLast().changedAt().toInstant())")
  WriteOffResponse toResponse(WriteOff writeOff);

  com.cryptoswap.exchange.api.model.WriteOffStatus toStatus(WriteOff.Status status);

  OpsPostingEntryResponse toResponse(PostingEntry entry);

  default CryptoAmountResponse toResponse(CryptoAmount amount) {
    return new CryptoAmountResponse(amount.toPlainString(),
      com.cryptoswap.exchange.api.model.Asset.valueOf(amount.asset().name()));
  }

  default WriteOffOrder toOrder(String key, WriteOffAction action, WriteOffOrderRequest request, Operator operator) {
    return new WriteOffOrder(key, action, request.reason(), new UserDetails(operator.name()));
  }
}
