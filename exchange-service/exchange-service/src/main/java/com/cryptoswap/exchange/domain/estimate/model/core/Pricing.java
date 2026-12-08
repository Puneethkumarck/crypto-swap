package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.Objects;

public record Pricing(VenueTerms terms, Margin margin) {

  private static final BigDecimal NETWORK_FEES_IN_MINIMUM = BigDecimal.TWO;

  public Pricing {
    Objects.requireNonNull(terms, "terms");
    Objects.requireNonNull(margin, "margin");
  }

  public Limits limits() {
    var send = terms.pair().send();
    var coversNetworkFee = CryptoAmount.roundedUp(
      terms.networkFee().value().multiply(NETWORK_FEES_IN_MINIMUM).divide(factor(), MathContext.DECIMAL128), send);
    var minimum = CryptoAmount.larger(terms.venueMinimum(), coversNetworkFee);
    var maximum = terms.venueMaximum();
    if (!minimum.isLessThan(maximum)) {
      throw VenueUnavailableException.noAmountBetween(minimum, maximum);
    }
    return new Limits(minimum, maximum);
  }

  public Estimate estimate(EnteredAmount entered) {
    var pair = terms.pair();
    var asset = entered.side() == Side.SEND ? pair.send() : pair.receive();
    if (entered.amount().asset() != asset) {
      throw new IllegalArgumentException("An amount to %s of %s must be in %s, got %s".formatted(
        entered.side().name().toLowerCase(Locale.ROOT), pair, asset, entered.amount()));
    }
    var limits = limits();
    return switch (entered.side()) {
      case SEND -> {
        var send = entered.amount();
        requireWithin(send, limits);
        var receive = CryptoAmount.roundedDown(
          send.value().multiply(factor()).subtract(terms.networkFee().value()), pair.receive());
        yield new Estimate(pair, Side.SEND, send, receive, limits);
      }
      case RECEIVE -> {
        var receive = entered.amount();
        var send = CryptoAmount.roundedUp(
          receive.value().add(terms.networkFee().value()).divide(factor(), MathContext.DECIMAL128), pair.send());
        requireWithin(send, limits);
        yield new Estimate(pair, Side.RECEIVE, send, receive, limits);
      }
    };
  }

  private BigDecimal factor() {
    return terms.price()
      .multiply(BigDecimal.ONE.subtract(terms.venueFeeRate()))
      .multiply(BigDecimal.ONE.subtract(margin.rate()));
  }

  private static void requireWithin(CryptoAmount send, Limits limits) {
    if (send.isLessThan(limits.minimum())) {
      throw BelowMinimumException.of(limits.minimum());
    }
    if (send.isGreaterThan(limits.maximum())) {
      throw AboveMaximumException.of(limits.maximum());
    }
  }
}
