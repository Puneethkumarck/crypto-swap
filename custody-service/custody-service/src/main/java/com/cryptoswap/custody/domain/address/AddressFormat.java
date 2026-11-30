package com.cryptoswap.custody.domain.address;

import com.cryptoswap.custody.domain.common.model.Network;
import java.util.regex.Pattern;

// The shape of a mainnet address on each network (BIP-173 allows bech32 in one case, lower or
// upper). Checksums are left to the custody vendor.
public enum AddressFormat {

  BITCOIN(Network.BITCOIN,
    "^(?:[13][a-km-zA-HJ-NP-Z1-9]{25,34}|bc1[ac-hj-np-z02-9]{11,71}|BC1[AC-HJ-NP-Z02-9]{11,71})$",
    "a legacy address starting with 1 or 3, "
      + "or a bech32 address starting with bc1, all in lower or all in upper case"), ETHEREUM(Network.ETHEREUM,
        "^0x[0-9a-fA-F]{40}$",
        "0x followed by 40 hexadecimal characters");

  private final Network network;
  private final Pattern pattern;
  private final String description;

  AddressFormat(Network network, String regex, String description) {
    this.network = network;
    this.pattern = Pattern.compile(regex);
    this.description = description;
  }

  public static AddressFormat of(Network network) {
    for (var format : values()) {
      if (format.network == network) {
        return format;
      }
    }
    throw new IllegalArgumentException("No address format for " + network);
  }

  public boolean matches(String address) {
    return pattern.matcher(address).matches();
  }

  public String description() {
    return description;
  }
}
