package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.marketOrder;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.venueFill;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.BTC_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.ETH_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.FILTER_FAILURE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.NEW_ORDER_REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.TRADING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.buy;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.exchangeInfoWithoutMarketMinimumOf;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.fill;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.found;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.foundOffering;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.placed;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.placedOffering;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.placedWithoutOrigQty;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.sell;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.trade;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.venueorder.VenueOrderGateway;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TickerPriceResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

// The order adapter as the service wires it: its Feign client, request signing, timeouts and the
// translation of Binance's answers.
class BinanceOrderAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String ORDER_PATH = "/api/v3/order";
  private static final int RATE_LIMIT_BAN = 418;

  private final BinanceStubs stubs;
  private final VenueOrderGateway orders;

  @Autowired
  BinanceOrderAdapterIntegrationTest(ObjectMapper objectMapper, VenueOrderGateway orders) {
    super(objectMapper);
    this.stubs = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.orders = orders;
  }

  @BeforeEach
  void stubMarkets() {
    stubs.stubMarket(ETH_USDT, TRADING);
    stubs.stubMarket(BTC_USDT, TRADING);
  }

  @Nested
  class WhenPlacing {

    @Test
    void shouldSellTheBaseAssetAndReportTheFillWithItsCommissions() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.25000000",
        fill("3000.00000000", "0.25000000", "0.75000000", "USDT"),
        fill("3001.00000000", "0.25000000", "0.75012500", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.5", "1500.25", "1.500125")));
    }

    @Test
    void shouldRoundTheQuantityDownToTheMarketsStep() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.1234"), placed(ETH_USDT, "SELL", "FILLED", "0.12340000", "370.20000000",
        fill("3000.00000000", "0.12340000", "0.37020000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.123456789", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.1234", "370.2", "0.3702")));
    }

    @Test
    void shouldRejectAnAmountBelowOneStepWithoutPlacingIt() {
      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.00005", Asset.USDT));

      // then
      assertThat(placement).isEqualTo(
        new VenuePlacement.Rejected("The amount 0.00005 ETH is below one step (0.0001) of the ETHUSDT market"));
      assertThat(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(ORDER_PATH)))).isEmpty();
    }

    @Test
    void shouldSpendTheQuoteAssetAndReportAPartFill() {
      // given
      stubs.stubOrder(buy(BTC_USDT, "1000"), placed(BTC_USDT, "BUY", "EXPIRED", "0.01200000", "600.00000000",
        fill("50000.00000000", "0.01200000", "0.00001200", "BTC")));

      // when
      var placement = orders.place(marketOrder(Asset.USDT, "1000", Asset.BTC));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("600", "0.012", "0.000012", "400")));
    }

    // Self-trade prevention expired the rest of the order: it fills no more.
    @Test
    void shouldReportAPartFillThatExpiredInMatch() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED_IN_MATCH", "0.50000000", "0.20000000",
        "600.00000000",
        fill("3000.00000000", "0.20000000", "0.60000000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.2", "600", "0.6", "0.3")));
    }

    // What the step rounded off was never offered, so only what was offered and not executed is tradable.
    @Test
    void shouldReportOnlyWhatWasOfferedAsTradableWhenTheAmountIsFinerThanTheStep() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.1234"), placedOffering(ETH_USDT, "EXPIRED", "0.12340000", "0.10000000",
        "300.00000000", fill("3000.00000000", "0.10000000", "0.30000000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.123456789", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.1", "300", "0.3", "0.0234")));
    }

    // Binance spent what it could of quoteOrderQty: the change it could not spend is not tradable.
    @Test
    void shouldReportNothingTradableWhenAFilledOrderLeavesQuoteAssetUnspent() {
      // given
      stubs.stubOrder(buy(BTC_USDT, "1000"), placed(BTC_USDT, "BUY", "FILLED", "0.01999980", "999.99000000",
        fill("50000.00000000", "0.01999980", "0.00001999", "BTC")));

      // when
      var placement = orders.place(marketOrder(Asset.USDT, "1000", Asset.BTC));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("999.99", "0.0199998", "0.00001999", "0")));
    }

    @Test
    void shouldReportTheWholeOfferAsTradableWhenNothingExecuted() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED", "0.50000000", "0.00000000",
        "0.00000000"));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0", "0", "0", "0.5")));
    }

    @Test
    void shouldRefuseAPartFillThatDoesNotSayWhatItOffered() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedWithoutOrigQty(ETH_USDT, "EXPIRED", "0.20000000", "600.00000000",
        fill("3000.00000000", "0.20000000", "0.60000000", "USDT")));
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance gave no offered quantity for order " + order.clientOrderId());
    }

    // 0.0001 ETH at 3000 is worth 0.3 USDT, below the market's minimum notional of 5 USDT.
    @Test
    void shouldReportNothingTradableWhenTheRemainderIsWorthLessThanTheMinimumNotional() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED", "0.50000000", "0.49990000",
        "1499.70000000", fill("3000.00000000", "0.49990000", "1.49970000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.4999", "1499.7", "1.4997", "0")));
    }

    // Binance applies the minimum notional to a MARKET order only when the market says so.
    @Test
    void shouldReportTheRemainderAsTradableWhenTheMinimumNotionalDoesNotApplyToMarketOrders() {
      // given
      stubs.stubExchangeInfo(ETH_USDT.symbol(), exchangeInfoWithoutMarketMinimumOf(ETH_USDT));
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED", "0.50000000", "0.49990000",
        "1499.70000000", fill("3000.00000000", "0.49990000", "1.49970000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.4999", "1499.7", "1.4997", "0.0001")));
    }

    // 0.002 ETH at 2500 is worth 5 USDT, the market's minimum notional.
    @Test
    void shouldReportTheRemainderAsTradableWhenItIsWorthTheMinimumNotional() {
      // given
      stubs.stubTickerPrice(ETH_USDT.symbol(), new TickerPriceResponse(ETH_USDT.symbol(), "2500.00000000"));
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED", "0.50000000", "0.49800000",
        "1494.00000000", fill("3000.00000000", "0.49800000", "1.49400000", "USDT")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.498", "1494", "1.494", "0.002")));
    }

    @Test
    void shouldReportNothingTradableWhenTheQuoteAssetLeftIsBelowTheMinimumNotional() {
      // given
      stubs.stubOrder(buy(BTC_USDT, "1000"), placed(BTC_USDT, "BUY", "EXPIRED", "0.01992000", "996.00000000",
        fill("50000.00000000", "0.01992000", "0.00001992", "BTC")));

      // when
      var placement = orders.place(marketOrder(Asset.USDT, "1000", Asset.BTC));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("996", "0.01992", "0.00001992", "0")));
    }

    // 6 USDT at 1000000 buys 0.000006 BTC, less than the market's step of 0.00001.
    @Test
    void shouldReportNothingTradableWhenTheQuoteAssetLeftBuysLessThanOneStep() {
      // given
      stubs.stubTickerPrice(BTC_USDT.symbol(), new TickerPriceResponse(BTC_USDT.symbol(), "1000000.00000000"));
      stubs.stubOrder(buy(BTC_USDT, "1000"), placed(BTC_USDT, "BUY", "EXPIRED", "0.01988000", "994.00000000",
        fill("50000.00000000", "0.01988000", "0.00001988", "BTC")));

      // when
      var placement = orders.place(marketOrder(Asset.USDT, "1000", Asset.BTC));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("994", "0.01988", "0.00001988", "0")));
    }

    // The order exists, so a failure to read the price leaves its outcome to a look-up.
    @Test
    void shouldReportNoAnswerWhenThePriceCannotBeReadAfterAPartFill() {
      // given
      stubs.tickerPrice().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placedOffering(ETH_USDT, "EXPIRED", "0.50000000", "0.20000000",
        "600.00000000", fill("3000.00000000", "0.20000000", "0.60000000", "USDT")));

      // when / then
      assertThatThrownBy(() -> orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT)))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }

    @Test
    void shouldRefuseAPlacementWhoseFillsDoNotAddUpToTheExecutedQuantity() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.25000000",
        fill("3000.00000000", "0.25000000", "0.75000000", "USDT")));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance lists trades of 0.25 for order %s, which executed 0.5".formatted(order.clientOrderId()));
    }

    // The connection closed after the placement was sent: Binance may have executed it, so it is
    // sent once and its outcome is unknown, never "not taken".
    @Test
    void shouldSendAPlacementOnceWhenTheConnectionClosesWithoutAnAnswer() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(aResponse().withFault(Fault.EMPTY_RESPONSE));

      // when
      var thrown = catchThrowable(() -> orders.place(order));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueServerException.class).hasMessage("Binance did not answer");
      assertThat(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(ORDER_PATH)))).hasSize(1);
    }

    @Test
    void shouldReportNoFeeForAZeroCommissionInAnotherCoin() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.00000000",
        fill("3000.00000000", "0.50000000", "0.00000000", "BNB")));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.5", "1500", "0")));
    }

    @Test
    void shouldRefuseAnAnswerWithACommissionInAnotherCoin() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.00000000",
        fill("3000.00000000", "0.50000000", "0.00150000", "BNB")));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance charged order %s a commission in BNB, not USDT".formatted(order.clientOrderId()));
    }

    @Test
    void shouldReportAnOrderBinanceRejected() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "REJECTED", "0.00000000", "0.00000000"));

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).isEqualTo(new VenuePlacement.Rejected("Binance reported the order REJECTED"));
    }

    @Test
    void shouldRefuseAnOrderThatIsNotFinal() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "NEW", "0.00000000", "0.00000000"));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance reports order %s as NEW, not final".formatted(order.clientOrderId()));
    }

    @Test
    void shouldReportAnOrderBinanceRefusedForTheBalance() {
      // given
      stubs.stubRejectedOrder(sell(ETH_USDT, "0.5"), NEW_ORDER_REJECTED);

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).isEqualTo(new VenuePlacement.Rejected("Binance refused the order with 400 and code -2010"));
    }

    @Test
    void shouldReportAnOrderBinanceRefusedForAFilter() {
      // given
      stubs.stubRejectedOrder(sell(ETH_USDT, "0.5"), FILTER_FAILURE);

      // when
      var placement = orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).isEqualTo(new VenuePlacement.Rejected("Binance refused the order with 400 and code -1013"));
    }

    // A stale timestamp is refused before anything is executed, and is no decision about the order.
    @Test
    void shouldReportThatBinanceDidNotTakeARequestWithAStaleTimestamp() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().refuses(sell(ETH_USDT, "0.5"), -1021,
        "Timestamp for this request is outside of the recvWindow.");

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }

    @Test
    void shouldReportThatNothingWasPlacedWhenTheStepCannotBeRead() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.exchangeInfo().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
      assertThat(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(ORDER_PATH)))).isEmpty();
    }

    @Test
    void shouldReportThatBinanceDidNotTakeAnOrderItRateLimited() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(HttpStatus.TOO_MANY_REQUESTS);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }

    // Binance's TIMEOUT: the request reached it and whether the order executed is unknown, so the
    // attempt is kept for a look-up.
    @Test
    void shouldReportABadRequestWithAnUnknownExecutionStatusAsNoDecision() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().refuses(sell(ETH_USDT, "0.5"), -1007,
        "Timeout waiting for response from backend server. Send status unknown; execution status unknown.");

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 400");
    }

    @Test
    void shouldReportARequestTimeoutAsNoDecision() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(aResponse().withStatus(HttpStatus.REQUEST_TIMEOUT.value())
        .withHeader("Content-Type", "application/json")
        .withBody("{\"code\":-1007,\"msg\":\"Send status unknown; execution status unknown.\"}"));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 408");
    }

    @Test
    void shouldReportAnUnlistedClientErrorAsNoDecision() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(HttpStatus.CONFLICT);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 409");
    }

    @Test
    void shouldReportThatBinanceDidNotTakeAnOrderWhileItBansOurAddress() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(aResponse().withStatus(RATE_LIMIT_BAN));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }

    @Test
    void shouldReportThatBinanceDidNotTakeAnOrderItForbade() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(HttpStatus.FORBIDDEN);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }

    @Test
    void shouldRefuseAFilledPlacementThatListsNoFills() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.25000000"));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance lists no fills for filled order " + order.clientOrderId());
    }

    @Test
    void shouldReportAServerErrorAsNoAnswer() {
      // given
      stubs.newOrder().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

      // when / then
      assertThatThrownBy(() -> orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT)))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }

    @Test
    void shouldReportATimeoutAsNoAnswer() {
      // given
      stubs.newOrder().answersEveryRequestWith(okJson("{}").withFixedDelay(1500));

      // when / then
      assertThatThrownBy(() -> orders.place(marketOrder(Asset.ETH, "0.5", Asset.USDT)))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }

    @Test
    void shouldReportThatBinanceDidNotTakeAnOrderItRefusedOurCredentialsFor() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.newOrder().answersEveryRequestWith(aResponse().withStatus(HttpStatus.UNAUTHORIZED.value()));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }
  }

  @Nested
  class WhenLookingUp {

    @Test
    void shouldFindNothingUnderAClientOrderIdBinanceHasNotSeen() {
      // given
      stubs.stubNoOtherOrders();

      // when
      var placement = orders.find(marketOrder(Asset.ETH, "0.5", Asset.USDT));

      // then
      assertThat(placement).isEmpty();
    }

    @Test
    void shouldReadTheFeeOfAFoundOrderFromItsTrades() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        found(ETH_USDT, order.clientOrderId(), "SELL", "FILLED", "0.50000000", "1500.25000000"),
        List.of(trade(ETH_USDT, "3000.00000000", "0.25000000", "750.00000000", "0.75000000", "USDT"),
          trade(ETH_USDT, "3001.00000000", "0.25000000", "750.25000000", "0.75012500", "USDT")));

      // when
      var placement = orders.find(order);

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(Optional.of(new VenuePlacement.Placed(venueFill("0.5", "1500.25", "1.500125"))));
    }

    @Test
    void shouldReadTheTradableRemainderOfAFoundPartFill() {
      // given
      var order = marketOrder(Asset.ETH, "2", Asset.USDT);
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        foundOffering(ETH_USDT, order.clientOrderId(), "EXPIRED", "2.00000000", "1.20000000", "3600.00000000"),
        List.of(trade(ETH_USDT, "3000.00000000", "1.20000000", "3600.00000000", "3.60000000", "USDT")));

      // when
      var placement = orders.find(order);

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(Optional.of(new VenuePlacement.Placed(venueFill("1.2", "3600", "3.6", "0.8"))));
    }

    @Test
    void shouldReportNothingTradableOfAFoundPartFillWhoseRemainderIsBelowTheMinimumNotional() {
      // given
      var order = marketOrder(Asset.ETH, "2", Asset.USDT);
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        foundOffering(ETH_USDT, order.clientOrderId(), "EXPIRED", "2.00000000", "1.99990000", "5999.70000000"),
        List.of(trade(ETH_USDT, "3000.00000000", "1.99990000", "5999.70000000", "5.99970000", "USDT")));

      // when
      var placement = orders.find(order);

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(Optional.of(new VenuePlacement.Placed(venueFill("1.9999", "5999.7", "5.9997", "0"))));
    }

    // The trade list lags the order, or holds more trades than one page: the fee cannot be told.
    @Test
    void shouldRefuseAFoundOrderWhoseTradesDoNotAddUpToTheExecutedQuantity() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        found(ETH_USDT, order.clientOrderId(), "SELL", "FILLED", "0.50000000", "1500.25000000"),
        List.of(trade(ETH_USDT, "3000.00000000", "0.25000000", "750.00000000", "0.75000000", "USDT")));

      // when / then
      assertThatThrownBy(() -> orders.find(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance lists trades of 0.25 for order %s, which executed 0.5".formatted(order.clientOrderId()));
    }

    @Test
    void shouldRefuseAFoundOrderThatIsNotFinal() {
      // given
      var order = marketOrder(Asset.ETH, "0.5", Asset.USDT);
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        found(ETH_USDT, order.clientOrderId(), "SELL", "PARTIALLY_FILLED", "0.20000000", "600.00000000"), List.of());

      // when / then
      assertThatThrownBy(() -> orders.find(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance reports order %s as PARTIALLY_FILLED, not final".formatted(order.clientOrderId()));
    }

    @Test
    void shouldReportARefusedConfigurationOfTheLookUp() {
      // given
      stubs.queryOrder().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

      // when / then
      assertThatThrownBy(() -> orders.find(marketOrder(Asset.ETH, "0.5", Asset.USDT)))
        .isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 401");
    }

    @Test
    void shouldReportAServerErrorOfTheLookUp() {
      // given
      stubs.queryOrder().answersEveryRequestWith(HttpStatus.INTERNAL_SERVER_ERROR);

      // when / then
      assertThatThrownBy(() -> orders.find(marketOrder(Asset.ETH, "0.5", Asset.USDT)))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }
  }
}
