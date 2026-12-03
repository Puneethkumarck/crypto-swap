package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;

// custody-service judged an address a Guest gave not valid for its Asset. The message names the
// Asset and the common cause, so the Guest can fix it.
public class InvalidAddressException extends RuntimeException {

  // Which address was refused: one of the Guest's, or the one an operator returns an unassigned deposit to.
  public enum Role {
    RECIPIENT, REFUND, RETURN
  }

  private final Role role;

  private InvalidAddressException(Role role, String message) {
    super(message);
    this.role = role;
  }

  public static InvalidAddressException of(Role role, Asset asset, AddressVerdict verdict) {
    var name = switch (role) {
      case RECIPIENT -> "Recipient Address";
      case REFUND -> "Refund Address";
      case RETURN -> "return address";
    };
    var network = switch (asset.network()) {
      case BITCOIN -> "Bitcoin";
      case ETHEREUM -> "Ethereum";
    };
    var cause = verdict == AddressVerdict.WRONG_FORMAT
      ? "it does not have the format of an address on the %s network".formatted(network)
      : "it fails the %s network's check, which is often a typing mistake".formatted(network);
    return new InvalidAddressException(role, "The %s is not a valid %s address: %s".formatted(name, asset, cause));
  }

  public Role role() {
    return role;
  }
}
