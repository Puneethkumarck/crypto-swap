package com.cryptoswap.exchange.application.stream.mapper;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.events.TransferSettled;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.ValueMapping;

// custody-service's transfer result as the domain takes it: the reference, the outcome by its name, the hash and the
// network fee in its own Asset. Its contract marks no field as required, so a missing reference or outcome, a
// completed result without a hash, or a fee without its Asset (or the reverse) fails here or in TransferResult, and
// the record is dead-lettered at once. A result with no Exchange ID never reaches here (TransferResultConsumer).
@Mapper
public interface TransferResultMapper {

  TransferOutcome toDomain(com.cryptoswap.custody.api.model.TransferOutcome outcome);

  @ValueMapping(target = "USDT", source = "USDT_ERC20")
  @ValueMapping(target = "USDC", source = "USDC_ERC20")
  Asset toDomain(AssetCode asset);

  default TransferSettled toDomain(TransferSettledEvent result) {
    var exchangeId = Objects.requireNonNull(result.exchangeId(), "A transfer result has no Exchange ID");
    var reference = Objects.requireNonNull(result.idempotencyReference(), "A transfer result has no reference");
    var outcome = toDomain(Objects.requireNonNull(result.outcome(), "A transfer result has no outcome"));
    return new TransferSettled(exchangeId, reference,
      new TransferResult(outcome, result.transactionHash(), networkFeeOf(result)));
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
}
