package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.isNotTaken;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.marketOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.present;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.translate;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.venueorder.VenueOrderGateway;
import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.Market;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Order;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Translates between the VenueOrderGateway port and Binance's spot order API (ADR-0002, ADR-0022). An order
// is a MARKET order: selling the market's base Asset sends quantity, rounded down to the market's
// step size; selling its quote Asset sends quoteOrderQty, which Binance spends up to. The client
// order ID is the one the domain gives. No call is retried here (Architecture standard, retries on
// writes). A placement is: Rejected for the codes that refuse the order itself; not taken
// (PlacementNotTakenException) for the listed refusals given before anything executes (429, 418,
// 401, 403, and 400 with a stale timestamp), a connection never made, or a failure before the
// placement call; and otherwise unknown, since some 4xx answers (-1006, -1007) and every 5xx or
// timeout leave the execution status unknown. The error codes and statuses are from Binance's
// documentation, unverified until the vendor sandbox check (#47).
@Slf4j
@Component
@RequiredArgsConstructor
class BinanceOrderAdapter implements VenueOrderGateway {

  static final String MARKET = "MARKET";
  static final String FULL = "FULL";
  // Binance's NEW_ORDER_REJECTED (such as an insufficient balance) and FILTER_FAILURE: the codes
  // that refuse the order itself.
  static final int NEW_ORDER_REJECTED = -2010;
  static final int FILTER_FAILURE = -1013;
  private static final Set<Integer> ORDER_REFUSALS = Set.of(NEW_ORDER_REJECTED, FILTER_FAILURE);
  // Binance's NO_SUCH_ORDER: no order under the client order ID.
  static final int NO_SUCH_ORDER = -2013;
  static final String REFUSED = "Binance refused the order with %d and code %s";
  static final String REPORTED_REJECTED = "Binance reported the order REJECTED";
  static final String BELOW_ONE_STEP = "The amount %s %s is below one step (%s) of the %s market";

  private static final int BAD_REQUEST = 400;
  private static final String REJECTED = "REJECTED";
  private static final String FILLED = "FILLED";
  // Statuses after which an order fills no more.
  private static final Set<String> FINAL = Set.of("FILLED", "EXPIRED", "EXPIRED_IN_MATCH", "CANCELED");

  private final BinanceClient binance;
  private final ObjectMapper objectMapper;

  @Override
  public VenuePlacement place(MarketOrder order) {
    var market = marketOf(order.pair());
    var symbol = market.symbol();
    var amount = order.amount().value();
    String quantity = null;
    String quoteOrderQty = null;
    String side;
    if (market.sellsBase(order.pair())) {
      var step = stepSizeBeforePlacing(symbol, order);
      var stepped = amount.divide(step, 0, RoundingMode.DOWN).multiply(step);
      if (stepped.signum() == 0) {
        return new VenuePlacement.Rejected(BELOW_ONE_STEP.formatted(amount.toPlainString(), order.amount().asset(),
          step.stripTrailingZeros().toPlainString(), symbol));
      }
      side = "SELL";
      quantity = stepped.stripTrailingZeros().toPlainString();
    } else {
      side = "BUY";
      quoteOrderQty = amount.toPlainString();
    }
    Order answer;
    try {
      answer = binance.newOrder(symbol, side, MARKET, quantity, quoteOrderQty, order.clientOrderId(), FULL);
    } catch (FeignException e) {
      var status = e.status();
      var code = status == BAD_REQUEST ? errorCodeOf(e) : null;
      if (code != null && ORDER_REFUSALS.contains(code)) {
        log.warn("Binance refused the order clientOrderId={} symbol={} side={} status={} code={}",
          order.clientOrderId(), symbol, side, status, code);
        return new VenuePlacement.Rejected(REFUSED.formatted(status, code));
      }
      if (isNotTaken(e, code)) {
        log.warn("Binance did not take the order clientOrderId={} symbol={} side={} status={} code={}",
          order.clientOrderId(), symbol, side, status, code);
        throw PlacementNotTakenException.of(order.clientOrderId(), e);
      }
      throw translate(e);
    }
    var placed = required(answer, order);
    return placementOf(placed, market, order, () -> trades(placed.fills(), order));
  }

  @Override
  public Optional<VenuePlacement> find(MarketOrder order) {
    var market = marketOf(order.pair());
    Order answer;
    try {
      answer = binance.queryOrder(market.symbol(), order.clientOrderId());
    } catch (FeignException e) {
      if (e.status() == BAD_REQUEST && Objects.equals(errorCodeOf(e), NO_SUCH_ORDER)) {
        return Optional.empty();
      }
      throw translate(e);
    }
    var found = required(answer, order);
    return Optional.of(placementOf(found, market, order, () -> accountTrades(market, found)));
  }

  // A trade's quantity, commission and the coin the commission is charged in.
  private record Trade(BigDecimal quantity, BigDecimal commission, @Nullable String commissionAsset) {
  }

  private interface TradesReader {

    List<Trade> read();
  }

  private VenuePlacement placementOf(Order answer, Market market, MarketOrder order, TradesReader trades) {
    var status = answer.status();
    if (REJECTED.equals(status)) {
      return new VenuePlacement.Rejected(REPORTED_REJECTED);
    }
    if (status == null || !FINAL.contains(status)) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance reports order %s as %s, not final".formatted(order.clientOrderId(), status));
    }
    var executed = answer.executedQty();
    var quoteQuantity = answer.cummulativeQuoteQty();
    var venueOrderId = answer.orderId();
    if (executed == null || quoteQuantity == null || venueOrderId == null || executed.signum() < 0
      || quoteQuantity.signum() < 0) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave no executed quantities for order " + order.clientOrderId());
    }
    var receive = order.pair().receive();
    var fee = executed.signum() == 0
      ? BigDecimal.ZERO
      : feeOf(tradesOf(executed, trades.read(), order), receive, order);
    var sellsBase = market.sellsBase(order.pair());
    var sold = sellsBase ? executed : quoteQuantity;
    var proceeds = sellsBase ? quoteQuantity : executed;
    return new VenuePlacement.Placed(new VenueFill(venueOrderId.toString(), sold, proceeds, fee,
      tradableRemainderOf(answer, market, sellsBase, order)));
  }

  // What the order offered and did not execute, as far as a further order can still sell it (#26):
  // a whole number of the market's steps worth at least its minimum notional. A FILLED order leaves
  // none: Binance sold all it offered, and when selling the quote Asset it spent what it could.
  // Selling the base Asset, the order offered origQty, the amount rounded down to the market's step,
  // so what was rounded off is never tradable; selling the quote Asset, it offered the amount. The
  // limits are read only when something is left. The order exists by then, so a failure to read
  // them leaves its outcome to a look-up. The price is the last one, while Binance applies the
  // minimum to a MARKET order at its reference or average price, so the notional is an estimate: a
  // remainder Binance refuses all the same fails the next order (unverified until the vendor sandbox
  // check, #47).
  private BigDecimal tradableRemainderOf(Order answer, Market market, boolean sellsBase, MarketOrder order) {
    if (FILLED.equals(answer.status())) {
      return BigDecimal.ZERO;
    }
    var offered = sellsBase ? answer.origQty() : order.amount().value();
    var executed = sellsBase ? answer.executedQty() : answer.cummulativeQuoteQty();
    if (offered == null || executed == null) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave no offered quantity for order " + order.clientOrderId());
    }
    var remainder = offered.subtract(executed).max(BigDecimal.ZERO);
    if (remainder.signum() == 0) {
      return BigDecimal.ZERO;
    }
    var limits = limitsOf(market.symbol());
    var price = priceOf(market.symbol());
    var steps = (sellsBase ? remainder : remainder.divide(price, MathContext.DECIMAL128))
      .divide(limits.step(), 0, RoundingMode.DOWN);
    var tradable = sellsBase ? steps.multiply(limits.step()) : remainder;
    var notional = sellsBase ? tradable.multiply(price) : tradable;
    if (steps.signum() == 0 || notional.compareTo(limits.minNotional()) < 0) {
      return BigDecimal.ZERO;
    }
    return tradable;
  }

  // The market's step and minimum notional.
  private record Limits(BigDecimal step, BigDecimal minNotional) {
  }

  private Limits limitsOf(String symbol) {
    var filters = filtersOf(symbol);
    var notional = filters.stream()
      .filter(filter -> "NOTIONAL".equals(filter.filterType()))
      .filter(filter -> filter.minNotional() != null && filter.minNotional().signum() >= 0)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no NOTIONAL minimum for " + symbol));
    // Binance applies the minimum to a MARKET order only when applyMinToMarket is set; without the
    // flag it is taken to apply.
    var minNotional = Boolean.FALSE.equals(notional.applyMinToMarket())
      ? BigDecimal.ZERO
      : Objects.requireNonNull(notional.minNotional());
    return new Limits(stepOf(symbol, filters), minNotional);
  }

  private BigDecimal priceOf(String symbol) {
    BinanceResponses.TickerPrice ticker;
    try {
      ticker = binance.tickerPrice(symbol);
    } catch (FeignException e) {
      throw translate(e);
    }
    var price = ticker == null ? null : ticker.price();
    if (price == null || price.signum() <= 0) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave no price for " + symbol);
    }
    return price;
  }

  // The trades of an order that executed, when they are all of them: a trade list that lags the
  // order, or holds more trades than one page, would understate the fee.
  private static List<Trade> tradesOf(BigDecimal executed, List<Trade> trades, MarketOrder order) {
    var traded = trades.stream().map(Trade::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    if (traded.compareTo(executed) != 0) {
      throw VenueUnavailableException.unexpectedAnswer("Binance lists trades of %s for order %s, which executed %s"
        .formatted(traded.stripTrailingZeros().toPlainString(), order.clientOrderId(),
          executed.stripTrailingZeros().toPlainString()));
    }
    return trades;
  }

  // The sum of the commissions, all in the Asset received. A commission in another coin (BNB) cannot
  // be told in that Asset, so the answer cannot be used; a zero commission in any coin is none.
  private static BigDecimal feeOf(List<Trade> trades, Asset receive, MarketOrder order) {
    var fee = BigDecimal.ZERO;
    for (var trade : trades) {
      if (trade.commission().signum() < 0) {
        throw VenueUnavailableException.unexpectedAnswer(
          "Binance reports a negative commission for order " + order.clientOrderId());
      }
      if (trade.commission().signum() > 0 && !receive.name().equals(trade.commissionAsset())) {
        throw VenueUnavailableException.unexpectedAnswer("Binance charged order %s a commission in %s, not %s"
          .formatted(order.clientOrderId(), trade.commissionAsset(), receive));
      }
      fee = fee.add(trade.commission());
    }
    return fee;
  }

  // A FULL answer carries the order's fills; an order that executed has at least one.
  private static List<Trade> trades(@Nullable List<BinanceResponses.@Nullable Fill> fills, MarketOrder order) {
    var trades = present(fills)
      .map(fill -> new Trade(quantityOf(fill.qty()), commissionOf(fill.commission()), fill.commissionAsset()))
      .toList();
    if (trades.isEmpty()) {
      throw VenueUnavailableException
        .unexpectedAnswer("Binance lists no fills for filled order " + order.clientOrderId());
    }
    return trades;
  }

  // Binance keeps an order's commissions on its trades, not on the order.
  private List<Trade> accountTrades(Market market, Order order) {
    var orderId = Objects.requireNonNull(order.orderId(), "orderId");
    List<BinanceResponses.@Nullable AccountTrade> answer;
    try {
      answer = binance.myTrades(market.symbol(), orderId);
    } catch (FeignException e) {
      throw translate(e);
    }
    var trades = present(answer).filter(trade -> orderId.equals(trade.orderId()))
      .map(trade -> new Trade(quantityOf(trade.qty()), commissionOf(trade.commission()), trade.commissionAsset()))
      .toList();
    if (trades.isEmpty()) {
      throw VenueUnavailableException.unexpectedAnswer("Binance lists no trades for filled order " + orderId);
    }
    return trades;
  }

  private static BigDecimal quantityOf(@Nullable BigDecimal quantity) {
    if (quantity == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave a trade without its quantity");
    }
    return quantity;
  }

  private static BigDecimal commissionOf(@Nullable BigDecimal commission) {
    if (commission == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave a trade without its commission");
    }
    return commission;
  }

  private static Order required(@Nullable Order answer, MarketOrder order) {
    if (answer == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave no order for " + order.clientOrderId());
    }
    if (!order.clientOrderId().equals(answer.clientOrderId())) {
      throw VenueUnavailableException.unexpectedAnswer("Binance answered order %s for %s".formatted(
        answer.clientOrderId(), order.clientOrderId()));
    }
    return answer;
  }

  // The step is read before the placement is sent, so a failure to read it placed nothing.
  private BigDecimal stepSizeBeforePlacing(String symbol, MarketOrder order) {
    try {
      return stepSize(symbol);
    } catch (VenueUnavailableException | VenueRefusedException e) {
      throw PlacementNotTakenException.of(order.clientOrderId(), e);
    }
  }

  private BigDecimal stepSize(String symbol) {
    return stepOf(symbol, filtersOf(symbol));
  }

  private static BigDecimal stepOf(String symbol, List<BinanceResponses.Filter> filters) {
    return filters.stream()
      .filter(filter -> "LOT_SIZE".equals(filter.filterType()))
      .map(BinanceResponses.Filter::stepSize)
      .filter(step -> step != null && step.signum() > 0)
      .map(Objects::requireNonNull)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no LOT_SIZE step for " + symbol));
  }

  private List<BinanceResponses.Filter> filtersOf(String symbol) {
    BinanceResponses.ExchangeInfo info;
    try {
      info = binance.exchangeInfo(symbol);
    } catch (FeignException e) {
      throw translate(e);
    }
    return present(info == null ? null : info.symbols())
      .filter(candidate -> symbol.equals(candidate.symbol()))
      .flatMap(candidate -> present(candidate.filters()))
      .toList();
  }

  private @Nullable Integer errorCodeOf(FeignException e) {
    return BinanceCalls.errorCodeOf(e, objectMapper);
  }
}
