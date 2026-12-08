package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnSettled;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.ValueMapping;

@Mapper
public interface TransferResultMapper {

  TransferOutcome toDomain(com.cryptoswap.custody.api.model.TransferOutcome outcome);

  @ValueMapping(target = "USDT", source = "USDT_ERC20")
  @ValueMapping(target = "USDC", source = "USDC_ERC20")
  Asset toDomain(AssetCode asset);

  default TransferSettled toTransferSettled(TransferSettledEvent result) {
    var exchangeId = Objects.requireNonNull(result.exchangeId(), "A transfer result has no Exchange ID");
    var reference = Objects.requireNonNull(result.idempotencyReference(), "A transfer result has no reference");
    var outcome = toDomain(Objects.requireNonNull(result.outcome(), "A transfer result has no outcome"));
    return new TransferSettled(exchangeId, reference,
      new TransferResult(outcome, result.transactionHash(), networkFeeOf(result)));
  }

  default UnassignedDepositReturnSettled toUnassignedDepositReturnSettled(TransferSettledEvent result) {
    var outcome = Objects.requireNonNull(result.outcome(), "A transfer result has no outcome");
    return new UnassignedDepositReturnSettled(
      Objects.requireNonNull(result.idempotencyReference(), "A transfer result has no reference"),
      outcome == com.cryptoswap.custody.api.model.TransferOutcome.COMPLETED, result.transactionHash(),
      feeOf(result.networkFee(), result.networkFeeAsset()), result.failureReason());
  }

  private @Nullable CryptoAmount networkFeeOf(TransferSettledEvent result) {
    var fee = result.networkFee();
    var asset = result.networkFeeAsset();
    if (fee == null && asset == null) {
      return null;
    }
    if (fee == null || asset == null) {
      throw new IllegalArgumentException("A transfer result's network fee and its Asset come together");
    }
    return new CryptoAmount(fee, toDomain(asset));
  }

  private @Nullable CryptoAmount feeOf(@Nullable BigDecimal fee, @Nullable AssetCode asset) {
    if (fee == null) {
      return null;
    }
    return new CryptoAmount(fee, toDomain(Objects.requireNonNull(asset, "A transfer result's fee has no Asset")));
  }
}
