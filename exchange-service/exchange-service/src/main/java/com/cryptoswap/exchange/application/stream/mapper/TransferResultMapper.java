package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;

// custody-service's result for the return of an unassigned deposit as the domain takes it: named by its reference,
// completed or failed, with the send's hash, the network fee in the Asset it was paid in, and why it failed. Its
// contract marks no field as required, so a missing one fails here or in UnassignedDepositReturnSettled (a completed
// return with no hash, a failed one with no reason), and the record is dead-lettered at once.
@Mapper
public interface TransferResultMapper {

  default UnassignedDepositReturnSettled toDomain(TransferSettledEvent result) {
    var outcome = Objects.requireNonNull(result.outcome(), "A transfer result has no outcome");
    return new UnassignedDepositReturnSettled(
      Objects.requireNonNull(result.idempotencyReference(), "A transfer result has no reference"),
      outcome == TransferOutcome.COMPLETED, result.transactionHash(),
      feeOf(result.networkFee(), result.networkFeeAsset()), result.failureReason());
  }

  // A fee is kept only with the Asset it was paid in.
  default @Nullable CryptoAmount feeOf(@Nullable BigDecimal fee, @Nullable AssetCode asset) {
    if (fee == null) {
      return null;
    }
    return new CryptoAmount(fee, toAsset(Objects.requireNonNull(asset, "A transfer result's fee has no Asset")));
  }

  default Asset toAsset(AssetCode asset) {
    return switch (asset) {
      case BTC -> Asset.BTC;
      case ETH -> Asset.ETH;
      case USDT_ERC20 -> Asset.USDT;
      case USDC_ERC20 -> Asset.USDC;
    };
  }
}
