package com.cryptoswap.exchange.infrastructure.workflow.mapper;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.infrastructure.workflow.PayoutSignal;
import org.mapstruct.Mapper;

@Mapper
public interface PayoutSignalMapper {

  default PayoutSignal toSignal(String reference, PayoutResult result) {
    var fee = result.fee();
    return new PayoutSignal(reference, result.outcome(), result.amount().asset(), result.amount().value(),
      result.venueWithdrawalReference(), result.transactionHash(), fee == null ? null : fee.value(),
      result.failureReason());
  }

  default PayoutResult toResult(PayoutSignal signal) {
    var fee = signal.fee();
    return new PayoutResult(signal.outcome(), new CryptoAmount(signal.amount(), signal.asset()),
      signal.venueWithdrawalReference(), signal.transactionHash(),
      fee == null ? null : new CryptoAmount(fee, signal.asset()), signal.failureReason());
  }
}
