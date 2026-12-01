package com.cryptoswap.custody.domain.address;

import com.cryptoswap.custody.domain.common.model.Network;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

// The shape of a mainnet address on each network (BIP-173 allows bech32 in one case, lower or
// upper), and the checksums the custody vendor does not check. BitGo verifies a Bitcoin
// address's checksum, but for Ethereum it checks the shape only, so the EIP-55 checksum of a
// mixed-case address is checked here.
public enum AddressFormat {

  BITCOIN(Network.BITCOIN,
    "^(?:[13][a-km-zA-HJ-NP-Z1-9]{25,34}|bc1[ac-hj-np-z02-9]{11,71}|BC1[AC-HJ-NP-Z02-9]{11,71})$",
    "a legacy address starting with 1 or 3, "
      + "or a bech32 address starting with bc1, all in lower or all in upper case"), ETHEREUM(Network.ETHEREUM,
        "^0x[0-9a-fA-F]{40}$",
        "0x followed by 40 hexadecimal characters");

  private static final int ETHEREUM_PREFIX_LENGTH = 2;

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

  // For an address that matches. True where the vendor checks the checksum.
  public boolean checksumHolds(String address) {
    return this != ETHEREUM || eip55ChecksumHolds(address.substring(ETHEREUM_PREFIX_LENGTH));
  }

  public String description() {
    return description;
  }

  // EIP-55: an address in one case carries no checksum. Otherwise each letter is upper case
  // exactly when the matching hex digit of Keccak-256(lower-case address) is 8 or more.
  private static boolean eip55ChecksumHolds(String hex) {
    var lower = hex.toLowerCase(Locale.ROOT);
    if (hex.equals(lower) || hex.equals(hex.toUpperCase(Locale.ROOT))) {
      return true;
    }
    var hash = Keccak256.digest(lower.getBytes(StandardCharsets.US_ASCII));
    for (int i = 0; i < hex.length(); i++) {
      var c = hex.charAt(i);
      if (Character.isLetter(c)) {
        var nibble = (hash[i / 2] >> (i % 2 == 0 ? 4 : 0)) & 0x0f;
        if (Character.isUpperCase(c) != (nibble >= 8)) {
          return false;
        }
      }
    }
    return true;
  }
}
