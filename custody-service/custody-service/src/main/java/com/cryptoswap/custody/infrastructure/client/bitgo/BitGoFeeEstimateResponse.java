package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigInteger;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoFeeEstimateResponse(
  @Nullable BigInteger feePerKb,
  @Nullable BigInteger feeEstimate,
  @Nullable BigInteger gasLimitEstimate) {
}
