package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.Objects;

// The Venue's terms with our Margin built in. The rate factor k is the price less the Venue fee
// rate and the Margin rate: price x (1 - fee rate) x (1 - Margin). Both are rates on the traded
// amount, so their order does not matter; the network fee is a fixed amount, taken last.
public record Pricing(VenueTerms terms, Margin margin) {

  private static final BigDecimal NETWORK_FEES_IN_MINIMUM = BigDecimal.TWO;

  public Pricing {
    Objects.requireNonNull(terms, "terms");
    Objects.requireNonNull(margin, "margin");
  }

  // The maximum is the Venue's. The minimum is the larger of the Venue's and the smallest send
  // amount whose Estimate is at least the network fee, so the fee never takes more than half of
  // what the Guest gets: 2 x network fee / k, rounded up.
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

  // Send amount x k less the network fee, rounded down so it never promises more than the price gives.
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
      // The receive amount plus the network fee, divided by k and rounded up: the smallest send
      // amount whose own Estimate is at least what the Guest asked for.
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
