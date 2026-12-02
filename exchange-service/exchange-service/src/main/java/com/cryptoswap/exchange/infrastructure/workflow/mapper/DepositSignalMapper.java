package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.DepositSignal;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

// A seen deposit as the Exchange Workflow's signal carries it, in plain values, and back (ADR-0024).
@Mapper(imports = CryptoAmount.class)
public interface DepositSignalMapper {

  @Mapping(target = "amount", source = "amount.value")
  @Mapping(target = "asset", source = "amount.asset")
  DepositSignal toSignal(SeenDeposit deposit);

  @Mapping(target = "amount", expression = "java(new CryptoAmount(signal.amount(), signal.asset()))")
  SeenDeposit toSeenDeposit(DepositSignal signal);
}
