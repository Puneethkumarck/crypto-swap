package com.cryptoswap.compliance.domain.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.time.Instant;
import java.util.UUID;

public record AddressScreening(
  UUID exchangeId,
  Asset asset,
  String address,
  ScreeningResult result,
  Decision decision,
  Instant screenedAt) {

  boolean isSettled() {
    return result != ScreeningResult.UNAVAILABLE;
  }
}
