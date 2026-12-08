package com.cryptoswap.compliance.api.model;

import java.util.regex.Pattern;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class RecipientAddressFormatValidator
  implements
    ConstraintValidator<RecipientAddressFormat, RecipientAddressScreeningRequest> {

  private static final Pattern BITCOIN = Pattern.compile(
    "[13][1-9A-HJ-NP-Za-km-z]{25,34}|bc1[02-9ac-hj-np-z]{39,59}|BC1[02-9AC-HJ-NP-Z]{39,59}");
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
