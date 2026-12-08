package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.InvalidAmountException;
import com.cryptoswap.exchange.domain.exceptions.TooManyDecimalsException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

public record EnteredAmount(Side side, CryptoAmount amount) {

  private static final Pattern PLAIN_DECIMAL = Pattern.compile("[0-9]+(\\.[0-9]+)?");

  public EnteredAmount {
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(amount, "amount");
  }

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
