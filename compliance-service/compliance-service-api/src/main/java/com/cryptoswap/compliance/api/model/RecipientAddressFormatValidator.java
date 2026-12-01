package com.cryptoswap.compliance.api.model;

import java.util.regex.Pattern;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// Checks the shape only (prefix, alphabet, length), not the checksum. A missing Asset or a blank address is left to
// their own constraints, so each mistake is reported once.
public class RecipientAddressFormatValidator
  implements
    ConstraintValidator<RecipientAddressFormat, RecipientAddressScreeningRequest> {

  // Base58 P2PKH or P2SH, or bech32 / bech32m in one case (BIP-173): P2WPKH has 42 characters, P2WSH and P2TR 62.
  private static final Pattern BITCOIN = Pattern.compile(
    "[13][1-9A-HJ-NP-Za-km-z]{25,34}|bc1[02-9ac-hj-np-z]{39,59}|BC1[02-9AC-HJ-NP-Z]{39,59}");
  // USDT and USDC are ERC-20 tokens, paid out to Ethereum addresses; EIP-55 mixes the case of the hex digits.
  private static final Pattern ETHEREUM = Pattern.compile("0x[0-9a-fA-F]{40}");

  @Override
  @SuppressWarnings("NullAway") // a request that breaks @NotNull or @NotBlank still reaches this validator
  public boolean isValid(RecipientAddressScreeningRequest request, ConstraintValidatorContext context) {
    var asset = request.asset();
    var address = request.address();
    if (asset == null || address == null || address.isBlank() || formatOf(asset).matcher(address).matches()) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
      .addPropertyNode("address")
      .addConstraintViolation();
    return false;
  }

  private static Pattern formatOf(Asset asset) {
    return switch (asset) {
      case BTC -> BITCOIN;
      case ETH, USDT, USDC -> ETHEREUM;
    };
  }
}
