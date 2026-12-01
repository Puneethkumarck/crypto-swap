package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.marketOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.present;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.translate;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.venueorder.VenueOrders;
import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.Market;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Order;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// Translates between the VenueOrders port and Binance's spot order API (ADR-0002, ADR-0022). An order
// is a MARKET order: selling the market's base Asset sends quantity, rounded down to the market's
// step size; selling its quote Asset sends quoteOrderQty, which Binance spends up to. The client
// order ID is the one the domain gives. No call is retried here: a placement is retried only through
// the consumer, after a look-up (Architecture standard, retries on writes). The error codes and
// statuses are from Binance's documentation, unverified until the vendor sandbox check (#47).
@Slf4j
@Component
@RequiredArgsConstructor
class BinanceOrderAdapter implements VenueOrders {

  static final String MARKET = "MARKET";
  static final String FULL = "FULL";
  // Binance's NEW_ORDER_REJECTED: also its answer to a second order under the client order ID of an
  // open one.
  static final int NEW_ORDER_REJECTED = -2010;
  // Binance's NO_SUCH_ORDER: no order under the client order ID.
  static final int NO_SUCH_ORDER = -2013;
  static final String REFUSED = "Binance refused the order with %d and code %s";
  static final String REPORTED_REJECTED = "Binance reported the order REJECTED";
  static final String BELOW_ONE_STEP = "The amount %s %s is below one step (%s) of the %s market";

  private static final int BAD_REQUEST = 400;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;
  private static final String REJECTED = "REJECTED";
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
      var step = stepSize(symbol);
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
      if (status == TOO_MANY_REQUESTS || status == RATE_LIMIT_BAN) {
        throw PlacementNotTakenException.of(order.clientOrderId(), e);
      }
      if (status == BAD_REQUEST) {
        var code = errorCodeOf(e);
        log.warn("Binance refused the order clientOrderId={} symbol={} side={} status={} code={}",
          order.clientOrderId(), symbol, side, status, code);
        var reason = REFUSED.formatted(status, code == null ? "none" : code.toString());
        // A refusal with no code may be the refusal of a duplicate too.
        return code == null || code == NEW_ORDER_REJECTED
          ? new VenuePlacement.RejectedMaybeDuplicate(reason)
          : new VenuePlacement.Rejected(reason);
      }
      throw translate(e);
    }
    var placed = required(answer, order);
    return placementOf(placed, market, order, () -> trades(placed.fills()));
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
  private record Trade(BigDecimal commission, @Nullable String commissionAsset) {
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
    var fee = executed.signum() == 0 ? BigDecimal.ZERO : feeOf(trades.read(), receive, order);
    var sellsBase = market.sellsBase(order.pair());
    var sold = sellsBase ? executed : quoteQuantity;
    var proceeds = sellsBase ? quoteQuantity : executed;
    return new VenuePlacement.Placed(new VenueFill(venueOrderId.toString(), sold, proceeds, fee));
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

  private static List<Trade> trades(@Nullable List<BinanceResponses.@Nullable Fill> fills) {
    return present(fills).map(fill -> new Trade(commissionOf(fill.commission()), fill.commissionAsset())).toList();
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
      .map(trade -> new Trade(commissionOf(trade.commission()), trade.commissionAsset())).toList();
    if (trades.isEmpty()) {
      throw VenueUnavailableException.unexpectedAnswer("Binance lists no trades for filled order " + orderId);
    }
    return trades;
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

  private BigDecimal stepSize(String symbol) {
    BinanceResponses.ExchangeInfo info;
    try {
      info = binance.exchangeInfo(symbol);
    } catch (FeignException e) {
      throw translate(e);
    }
    return present(info == null ? null : info.symbols())
      .filter(candidate -> symbol.equals(candidate.symbol()))
      .flatMap(candidate -> present(candidate.filters()))
      .filter(filter -> "LOT_SIZE".equals(filter.filterType()))
      .map(BinanceResponses.Filter::stepSize)
      .filter(step -> step != null && step.signum() > 0)
      .map(Objects::requireNonNull)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no LOT_SIZE step for " + symbol));
  }

  private @Nullable Integer errorCodeOf(FeignException e) {
    try {
      return objectMapper.readValue(e.contentUTF8(), BinanceResponses.ErrorAnswer.class).code();
    } catch (JacksonException unreadable) {
      log.debug("Binance refusal has no readable error code status={}", e.status(), unreadable);
      return null;
    }
  }
}
