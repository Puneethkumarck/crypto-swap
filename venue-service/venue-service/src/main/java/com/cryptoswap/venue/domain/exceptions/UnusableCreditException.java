package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.UUID;

// The Venue reported a credit for a watch that is not a positive amount of the watch's Asset. It
// counts as a failed check of that watch.
public class UnusableCreditException extends RuntimeException {

  private UnusableCreditException(String message) {
    super(message);
  }

  public static UnusableCreditException of(UUID watchId, BigDecimal reported, Asset asset) {
    return new UnusableCreditException("Watch %s credited %s, not a positive amount of %s with at most %d decimals"
      .formatted(watchId, reported.toPlainString(), asset, asset.decimals()));
  }
}
