package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.UUID;

public class UnusableCreditException extends RuntimeException {

  private UnusableCreditException(String message) {
    super(message);
  }

  public static UnusableCreditException of(UUID watchId, BigDecimal reported, Asset asset) {
    return new UnusableCreditException("Watch %s credited %s, not a positive amount of %s with at most %d decimals"
      .formatted(watchId, reported.toPlainString(), asset, asset.decimals()));
  }
}
