package com.cryptoswap.compliance.application.stream.mapper;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import org.mapstruct.Mapper;

@Mapper
public interface DepositScreeningRequestMapper {

  Asset toDomain(com.cryptoswap.compliance.api.model.Asset asset);

  // CryptoAmount refuses more decimals than the Asset has (ADR-0013).
  default DepositScreeningRequestedEvent toDomain(DepositScreeningRequest request) {
    var amount = new CryptoAmount(request.amount(), toDomain(request.asset()));
    return new DepositScreeningRequestedEvent(request.exchangeId(), request.reference(),
      new DepositTransaction(request.depositAddress(), request.transactionHash(), amount));
  }
}
