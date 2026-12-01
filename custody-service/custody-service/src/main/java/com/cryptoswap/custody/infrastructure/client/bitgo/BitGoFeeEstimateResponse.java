package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigInteger;
import org.jspecify.annotations.Nullable;

// BitGo's fee estimate (GET /api/v2/{coin}/tx/fee; BitGoJS baseCoin.feeEstimate). Bitcoin answers
// feePerKb in satoshi per kB; Ethereum answers feeEstimate, the fee in wei of a transfer of
// gasLimitEstimate gas, so their ratio is the gas price.
@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoFeeEstimateResponse(
  @Nullable BigInteger feePerKb,
  @Nullable BigInteger feeEstimate,
  @Nullable BigInteger gasLimitEstimate) {
}
