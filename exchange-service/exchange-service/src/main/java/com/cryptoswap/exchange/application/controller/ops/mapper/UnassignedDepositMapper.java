package com.cryptoswap.exchange.application.controller.ops.mapper;

import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositReturnResponse;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.application.security.Operator;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositSummary;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.DepositReturn;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// Between the Ops Console's unassigned deposits and the domain. A status and an Asset map by their names, an amount
// as a plain decimal string. The operator always comes from the key that admitted the request, never from the body.
@Mapper
public interface UnassignedDepositMapper {

  @Mapping(target = "id", source = "publicId")
  UnassignedDepositResponse toResponse(UnassignedDepositSummary summary);

  @Mapping(target = "id", source = "publicId")
  @Mapping(target = "status", expression = "java(toStatus(deposit.getCurrentState()))")
  @Mapping(target = "statusChangedAt", expression = "java(deposit.statusHistory().getLast().changedAt().toInstant())")
  UnassignedDepositResponse toResponse(UnassignedDeposit deposit);

  com.cryptoswap.exchange.api.model.UnassignedDepositStatus toStatus(UnassignedDeposit.Status status);

  @Nullable
  DepositReturnResponse toResponse(@Nullable DepositReturn depositReturn);

  default @Nullable CryptoAmountResponse toResponse(@Nullable CryptoAmount amount) {
    return amount == null
      ? null
      : new CryptoAmountResponse(amount.toPlainString(),
        com.cryptoswap.exchange.api.model.Asset.valueOf(amount.asset().name()));
  }

  default ReturnOrder toReturnOrder(IdempotencyKey key, ReturnUnassignedDepositRequest request, Operator operator) {
    return new ReturnOrder(key.toString(), request.destinationAddress(), request.reason(),
      new UserDetails(operator.name()));
  }
}
