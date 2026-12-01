package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

// An amount a Guest typed for one side of a pair, checked before anything is asked of the Venue.
public record EnteredAmount(Side side, CryptoAmount amount) {

  // Digits with at most one decimal point and digits on both sides of it: no sign, exponent, space or
  // grouping, which BigDecimal would otherwise accept or misread.
  private static final Pattern PLAIN_DECIMAL = Pattern.compile("[0-9]+(\\.[0-9]+)?");

  public EnteredAmount {
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(amount, "amount");
  }

  // Trailing zeros carry no value, so 0.5000000000 BTC is 0.5 BTC and fits its Asset.
  public static EnteredAmount parse(String text, Side side, Pair pair) {
    if (!PLAIN_DECIMAL.matcher(text).matches()) {
      throw InvalidAmountException.notAPositiveDecimal();
    }
    var value = new BigDecimal(text).stripTrailingZeros();
    if (value.signum() <= 0) {
      throw InvalidAmountException.notAPositiveDecimal();
    }
    var asset = assetOf(side, pair);
    if (value.scale() > asset.decimals()) {
      throw TooManyDecimalsException.forAsset(asset);
    }
    return new EnteredAmount(side, new CryptoAmount(value, asset));
  }

  private static Asset assetOf(Side side, Pair pair) {
    return switch (side) {
      case SEND -> pair.send();
      case RECEIVE -> pair.receive();
    };
  }
}
