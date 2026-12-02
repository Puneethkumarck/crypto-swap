package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.infrastructure.workflow.TransferSignal;
import org.mapstruct.Mapper;

// A transfer's result as the Exchange Workflow's signal carries it, in plain values, and back (ADR-0024). The fee
// travels as its value and its Asset, and is there only when both are.
@Mapper
public interface TransferSignalMapper {

  default TransferSignal toSignal(String reference, TransferResult result) {
    var fee = result.networkFee();
    return new TransferSignal(reference, result.outcome(), result.transactionHash(), fee == null ? null : fee.value(),
      fee == null ? null : fee.asset());
  }

  default TransferResult toResult(TransferSignal signal) {
    var value = signal.networkFee();
    var asset = signal.networkFeeAsset();
    return new TransferResult(signal.outcome(), signal.transactionHash(),
      value == null || asset == null ? null : new CryptoAmount(value, asset));
  }
}
