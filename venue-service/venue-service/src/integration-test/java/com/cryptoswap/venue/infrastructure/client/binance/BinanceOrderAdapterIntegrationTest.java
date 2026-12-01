package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.BTC_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.ETH_USDT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.FILTER_FAILURE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.NEW_ORDER_REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.ORDER_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.TRADING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.buy;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.exchangeInfoOf;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.fill;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.found;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.placed;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.sell;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.trade;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.PlacementNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.venueorder.VenueOrders;
import com.cryptoswap.venue.domain.venueorder.model.core.MarketOrder;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueFill;
import com.cryptoswap.venue.domain.venueorder.model.core.VenuePlacement;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

// The order adapter as the service wires it: its Feign client, request signing, timeouts and the
// translation of Binance's answers.
class BinanceOrderAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String ORDER_PATH = "/api/v3/order";
  private static final String REFERENCE = Long.toString(ORDER_ID);

  private final BinanceStubs stubs;
  private final VenueOrders orders;

  @Autowired
  BinanceOrderAdapterIntegrationTest(ObjectMapper objectMapper, VenueOrders orders) {
    super(objectMapper);
    this.stubs = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.orders = orders;
  }

  private static MarketOrder sellEth(String amount) {
    return new MarketOrder(UUID.randomUUID().toString(), new Pair(Asset.ETH, Asset.USDT),
      new CryptoAmount(new BigDecimal(amount), Asset.ETH));
  }

  private static MarketOrder buyBtcWithUsdt(String amount) {
    return new MarketOrder(UUID.randomUUID().toString(), new Pair(Asset.USDT, Asset.BTC),
      new CryptoAmount(new BigDecimal(amount), Asset.USDT));
  }

  private static VenueFill venueFill(String sold, String proceeds, String fee) {
    return new VenueFill(REFERENCE, new BigDecimal(sold), new BigDecimal(proceeds), new BigDecimal(fee));
  }

  @BeforeEach
  void stubMarkets() {
    stubs.stubExchangeInfo(ETH_USDT.symbol(), exchangeInfoOf(ETH_USDT, TRADING));
    stubs.stubExchangeInfo(BTC_USDT.symbol(), exchangeInfoOf(BTC_USDT, TRADING));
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
      var placement = orders.place(sellEth("0.5"));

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
      var placement = orders.place(sellEth("0.123456789"));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.1234", "370.2", "0.3702")));
    }

    @Test
    void shouldRejectAnAmountBelowOneStepWithoutPlacingIt() {
      // when
      var placement = orders.place(sellEth("0.00005"));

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
      var placement = orders.place(buyBtcWithUsdt("1000"));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("600", "0.012", "0.000012")));
    }

    @Test
    void shouldReportNoFeeForAZeroCommissionInAnotherCoin() {
      // given
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "FILLED", "0.50000000", "1500.00000000",
        fill("3000.00000000", "0.50000000", "0.00000000", "BNB")));

      // when
      var placement = orders.place(sellEth("0.5"));

      // then
      assertThat(placement).usingRecursiveComparison()
        .isEqualTo(new VenuePlacement.Placed(venueFill("0.5", "1500", "0")));
    }

    @Test
    void shouldRefuseAnAnswerWithACommissionInAnotherCoin() {
      // given
      var order = sellEth("0.5");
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
      var placement = orders.place(sellEth("0.5"));

      // then
      assertThat(placement).isEqualTo(new VenuePlacement.Rejected("Binance reported the order REJECTED"));
    }

    @Test
    void shouldRefuseAnOrderThatIsNotFinal() {
      // given
      var order = sellEth("0.5");
      stubs.stubOrder(sell(ETH_USDT, "0.5"), placed(ETH_USDT, "SELL", "NEW", "0.00000000", "0.00000000"));

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance reports order %s as NEW, not final".formatted(order.clientOrderId()));
    }

    @Test
    void shouldTellARefusalThatMayBeADuplicate() {
      // given
      stubs.stubRejectedOrder(sell(ETH_USDT, "0.5"), NEW_ORDER_REJECTED);

      // when
      var placement = orders.place(sellEth("0.5"));

      // then
      assertThat(placement)
        .isEqualTo(new VenuePlacement.RejectedMaybeDuplicate("Binance refused the order with 400 and code -2010"));
    }

    @Test
    void shouldTellARefusalForAnotherReason() {
      // given
      stubs.stubRejectedOrder(sell(ETH_USDT, "0.5"), FILTER_FAILURE);

      // when
      var placement = orders.place(sellEth("0.5"));

      // then
      assertThat(placement).isEqualTo(new VenuePlacement.Rejected("Binance refused the order with 400 and code -1013"));
    }

    @Test
    void shouldReportThatBinanceDidNotTakeAnOrderItRateLimited() {
      // given
      var order = sellEth("0.5");
      stubs.newOrder().answersEveryRequestWith(HttpStatus.TOO_MANY_REQUESTS);

      // when / then
      assertThatThrownBy(() -> orders.place(order))
        .isExactlyInstanceOf(PlacementNotTakenException.class)
        .hasMessage("The Venue did not take order " + order.clientOrderId());
    }

    @Test
    void shouldReportAServerErrorAsNoAnswer() {
      // given
      stubs.newOrder().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

      // when / then
      assertThatThrownBy(() -> orders.place(sellEth("0.5")))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }

    @Test
    void shouldReportATimeoutAsNoAnswer() {
      // given
      stubs.newOrder().answersEveryRequestWith(okJson("{}").withFixedDelay(1500));

      // when / then
      assertThatThrownBy(() -> orders.place(sellEth("0.5")))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }

    @Test
    void shouldReportARefusedConfiguration() {
      // given
      stubs.newOrder().answersEveryRequestWith(aResponse().withStatus(HttpStatus.UNAUTHORIZED.value()));

      // when / then
      assertThatThrownBy(() -> orders.place(sellEth("0.5")))
        .isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 401");
    }
  }

  @Nested
  class WhenLookingUp {

    @Test
    void shouldFindNothingUnderAClientOrderIdBinanceHasNotSeen() {
      // given
      stubs.stubNoOtherOrders();

      // when
      var placement = orders.find(sellEth("0.5"));

      // then
      assertThat(placement).isEmpty();
    }

    @Test
    void shouldReadTheFeeOfAFoundOrderFromItsTrades() {
      // given
      var order = sellEth("0.5");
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
    void shouldRefuseAFoundOrderThatIsNotFinal() {
      // given
      var order = sellEth("0.5");
      stubs.stubFoundOrder(ETH_USDT.symbol(), order.clientOrderId(),
        found(ETH_USDT, order.clientOrderId(), "SELL", "PARTIALLY_FILLED", "0.20000000", "600.00000000"), List.of());

      // when / then
      assertThatThrownBy(() -> orders.find(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance reports order %s as PARTIALLY_FILLED, not final".formatted(order.clientOrderId()));
    }

    @Test
    void shouldReportAServerErrorOfTheLookUp() {
      // given
      stubs.queryOrder().answersEveryRequestWith(HttpStatus.INTERNAL_SERVER_ERROR);

      // when / then
      assertThatThrownBy(() -> orders.find(sellEth("0.5")))
        .isExactlyInstanceOf(VenueServerException.class)
        .hasMessage("Binance did not answer");
    }
  }
}
