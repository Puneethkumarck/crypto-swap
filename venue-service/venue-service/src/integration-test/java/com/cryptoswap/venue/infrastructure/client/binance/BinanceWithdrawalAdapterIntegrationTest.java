package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.RECIPIENT_ADDRESS;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.withdrawalOrder;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.INSUFFICIENT_BALANCE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_AWAITING_APPROVAL;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_CANCELLED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_COMPLETED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_EMAIL_SENT;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_FAILURE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_PROCESSING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.WITHDRAWAL_TX_ID;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.withdrawal;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.withdrawalRecord;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.SendNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalOrder;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawHistoryRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import com.cryptoswap.venue.test.stubs.binance.WithdrawHistoryStubDefinition;
import com.cryptoswap.venue.test.stubs.binance.WithdrawStubDefinition;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

// The withdrawal adapter on the service's Feign client, with its request signing, timeouts and the
// translation of Binance's answers. Its clock is fixed, so the history window can be checked.
class BinanceWithdrawalAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final Instant FIRST_ATTEMPT = Instant.parse("2026-12-01T10:00:00Z");
  private static final Instant WINDOW_START = FIRST_ATTEMPT.minus(Duration.ofMinutes(1));
  private static final Clock SOON_AFTER = Clock.fixed(FIRST_ATTEMPT.plusSeconds(10), ZoneOffset.UTC);
  private static final Clock EIGHT_DAYS_LATER = Clock.fixed(FIRST_ATTEMPT.plus(Duration.ofDays(8)), ZoneOffset.UTC);

  private final BinanceStubs stubs;
  private final BinanceClient client;

  @Autowired
  BinanceWithdrawalAdapterIntegrationTest(ObjectMapper objectMapper, BinanceClient client) {
    super(objectMapper);
    this.stubs = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.client = client;
  }

  private BinanceWithdrawalAdapter adapter(Clock clock) {
    return new BinanceWithdrawalAdapter(client, objectMapper, clock);
  }

  private static WithdrawalOrder halfAnEth() {
    return withdrawalOrder(Asset.ETH, "0.5");
  }

  private void stubHistory(WithdrawalOrder order, int status, @Nullable String txId, @Nullable String fee) {
    stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(),
      List.of(withdrawalRecord("ETH", "ETH", order.withdrawOrderId(), "0.5", status, txId, fee)));
  }

  @Nested
  class WhenSending {

    @Test
    void shouldSendTheWithdrawalUnderItsWithdrawOrderIdAndReportBinancesId() {
      // given
      var order = halfAnEth();
      stubs.stubWithdrawalAccepted(withdrawal("ETH", "ETH", RECIPIENT_ADDRESS, "0.5"));

      // when
      var answer = adapter(SOON_AFTER).send(order);

      // then
      assertThat(answer).isEqualTo(new VenueWithdrawalSend.Accepted(WITHDRAWAL_ID));
      assertThat(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(WithdrawStubDefinition.PATH))
        .withQueryParam("withdrawOrderId", equalTo(order.withdrawOrderId())))).hasSize(1);
    }

    @Test
    void shouldSendAUsdtWithdrawalOnEthereum() {
      // given
      var order = withdrawalOrder(Asset.USDT, "1000.5");
      stubs.stubWithdrawalAccepted(withdrawal("USDT", "ETH", RECIPIENT_ADDRESS, "1000.5"));

      // when
      var answer = adapter(SOON_AFTER).send(order);

      // then
      assertThat(answer).isEqualTo(new VenueWithdrawalSend.Accepted(WITHDRAWAL_ID));
    }

    @Test
    void shouldReportARefusalWithItsStatusAndCodeButNoText() {
      // given
      stubs.stubWithdrawalRefused(withdrawal("ETH", "ETH", RECIPIENT_ADDRESS, "0.5"), INSUFFICIENT_BALANCE);

      // when
      var answer = adapter(SOON_AFTER).send(halfAnEth());

      // then
      assertThat(answer).isEqualTo(
        new VenueWithdrawalSend.Refused("Binance refused the withdrawal with 400 and code -4026"));
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 418, 401, 403})
    void shouldReportASendNotTakenForARefusalGivenBeforeBinanceActs(int status) {
      // given
      var order = halfAnEth();
      stubs.withdraw().answersEveryRequestWith(HttpStatus.valueOf(status));

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).send(order))
        .isInstanceOf(SendNotTakenException.class)
        .hasMessage("The Venue did not take withdrawal " + order.withdrawOrderId());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1021, -1022, -1003, -4005, -4015, -4041})
    void shouldReportASendNotTakenForARefusalBeforeBinanceActs(int code) {
      // given
      var order = halfAnEth();
      stubs.withdraw().refuses(withdrawal("ETH", "ETH", RECIPIENT_ADDRESS, "0.5"), code, "Not now");

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).send(order)).isInstanceOf(SendNotTakenException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1102, -4019, -4022, -4024, -4033, -4035})
    void shouldReportARefusalOfTheWithdrawalItself(int code) {
      // given
      stubs.withdraw().refuses(withdrawal("ETH", "ETH", RECIPIENT_ADDRESS, "0.5"), code, "Refused");

      // when
      var answer = adapter(SOON_AFTER).send(halfAnEth());

      // then
      assertThat(answer).isEqualTo(
        new VenueWithdrawalSend.Refused("Binance refused the withdrawal with 400 and code " + code));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1000, -1006, -1007, -4001, -4027})
    void shouldLeaveTheOutcomeOpenForARefusalThatDoesNotSayItWasNotTaken(int code) {
      // given
      var order = halfAnEth();
      stubs.withdraw().refuses(withdrawal("ETH", "ETH", RECIPIENT_ADDRESS, "0.5"), code, "Timeout");

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).send(order));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueRefusedException.class)
        .hasMessage("Binance refused a request built from our configuration with 400");
    }

    @Test
    void shouldLeaveTheOutcomeOpenForAnotherClientError() {
      // given
      stubs.withdraw().answersEveryRequestWith(HttpStatus.REQUEST_TIMEOUT);

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).send(halfAnEth()));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueRefusedException.class);
    }

    @Test
    void shouldLeaveTheOutcomeOpenForAServerError() {
      // given
      stubs.withdraw().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).send(halfAnEth()));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueServerException.class).hasMessage("Binance did not answer");
    }

    @Test
    void shouldLeaveTheOutcomeOpenForAnAnswerWithoutAnId() {
      // given
      var order = halfAnEth();
      stubs.withdraw().answersEveryRequestWith(okJson("{}"));

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).send(order))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance gave no withdrawal ID for withdrawal " + order.withdrawOrderId());
    }

    @Test
    void shouldSendAWithdrawalOnceWhenTheConnectionClosesWithoutAnAnswer() {
      // given
      stubs.withdraw().answersEveryRequestWith(aResponse().withFault(Fault.EMPTY_RESPONSE));

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).send(halfAnEth()));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueServerException.class).hasMessage("Binance did not answer");
      assertThat(WireMockHolder.server().findAll(postRequestedFor(urlPathEqualTo(WithdrawStubDefinition.PATH))))
        .hasSize(1);
    }
  }

  @Nested
  class WhenLookingUp {

    @Test
    void shouldFindTheWithdrawalBinanceListsUnderItsWithdrawOrderId() {
      // given
      var order = halfAnEth();
      stubHistory(order, WITHDRAWAL_PROCESSING, null, null);

      // when
      var found = adapter(SOON_AFTER).find(order, FIRST_ATTEMPT);

      // then
      assertThat(found).contains(WITHDRAWAL_ID);
    }

    @Test
    void shouldFindNothingWhenBinanceListsNone() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().listsNothingForOtherWithdrawals();

      // when
      var found = adapter(SOON_AFTER).find(order, FIRST_ATTEMPT);

      // then
      assertThat(found).isEqualTo(Optional.empty());
    }

    @Test
    void shouldAskFromAMinuteBeforeTheFirstAttemptUntilNow() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().listsNothingForOtherWithdrawals();

      // when
      adapter(SOON_AFTER).find(order, FIRST_ATTEMPT);

      // then
      assertThat(WireMockHolder.server().findAll(getRequestedFor(urlPathEqualTo(WithdrawHistoryStubDefinition.PATH))
        .withQueryParam("coin", equalTo("ETH"))
        .withQueryParam("withdrawOrderId", equalTo(order.withdrawOrderId()))
        .withQueryParam("startTime", equalTo(Long.toString(WINDOW_START.toEpochMilli())))
        .withQueryParam("endTime", equalTo(Long.toString(SOON_AFTER.millis()))))).hasSize(1);
    }

    @Test
    void shouldRefuseToChooseBetweenTwoWithdrawalsUnderOneWithdrawOrderId() {
      // given
      var order = halfAnEth();
      var listed = withdrawalRecord("ETH", "ETH", order.withdrawOrderId(), "0.5", WITHDRAWAL_PROCESSING, null, null);
      stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(), List.of(listed, listed));

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).find(order, FIRST_ATTEMPT))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance lists 2 withdrawals under withdrawal " + order.withdrawOrderId());
    }

    @Test
    void shouldRefuseAnAnswerNamingAnotherWithdrawal() {
      // given
      var order = halfAnEth();
      stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(), List.of(withdrawalRecord("ETH", "ETH",
        "another-withdrawal", "0.5", WITHDRAWAL_PROCESSING, null, null)));

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).find(order, FIRST_ATTEMPT))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance answered a query for withdrawal %s with another withdrawal"
          .formatted(order.withdrawOrderId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[null]"})
    void shouldRefuseAnAnswerThatSaysNothing(String body) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), body);

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).find(order, FIRST_ATTEMPT))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance gave no readable history for withdrawal " + order.withdrawOrderId());
    }

    @Test
    void shouldReportAnUnavailableHistory() {
      // given
      stubs.withdrawHistory().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).find(halfAnEth(), FIRST_ATTEMPT));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueServerException.class);
    }
  }

  @Nested
  class WhenAskingForTheStatus {

    @ParameterizedTest
    @ValueSource(ints = {WITHDRAWAL_EMAIL_SENT, WITHDRAWAL_AWAITING_APPROVAL, WITHDRAWAL_PROCESSING})
    void shouldReportAWithdrawalStillPending(int status) {
      // given
      var order = halfAnEth();
      stubHistory(order, status, null, null);

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Pending());
    }

    @Test
    void shouldReportAWithdrawalNotYetListedAsPending() {
      // given
      stubs.withdrawHistory().listsNothingForOtherWithdrawals();

      // when
      var reported = adapter(SOON_AFTER).status(halfAnEth(), FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Pending());
    }

    @Test
    void shouldReportACompletedWithdrawalWithItsHashAndFee() {
      // given
      var order = halfAnEth();
      stubHistory(order, WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, "0.00123");

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Completed(WITHDRAWAL_TX_ID, new BigDecimal("0.00123")));
    }

    @Test
    void shouldStillFindAWithdrawalPendingForMoreThanTheSevenDaysOfOneQuery() {
      // given
      var order = halfAnEth();
      stubHistory(order, WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, "0.00123");

      // when
      var reported = adapter(EIGHT_DAYS_LATER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Completed(WITHDRAWAL_TX_ID, new BigDecimal("0.00123")));
      assertThat(WireMockHolder.server().findAll(getRequestedFor(urlPathEqualTo(WithdrawHistoryStubDefinition.PATH))
        .withQueryParam("startTime", equalTo(Long.toString(WINDOW_START.toEpochMilli())))
        .withQueryParam("endTime", equalTo(Long.toString(WINDOW_START.plus(Duration.ofDays(6)).toEpochMilli())))))
        .hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({WITHDRAWAL_CANCELLED + ",cancelled", WITHDRAWAL_REJECTED + ",rejected",
      WITHDRAWAL_FAILURE + ",failure"})
    void shouldReportAWithdrawalBinanceReportsFailed(int status, String name) {
      // given
      var order = halfAnEth();
      stubHistory(order, status, null, null);

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Failed(
        "Binance reported the withdrawal %s (status %d)".formatted(name, status)));
    }

    @Test
    void shouldCountACompletedWithdrawalWithoutItsHash() {
      // given
      var order = halfAnEth();
      stubHistory(order, WITHDRAWAL_COMPLETED, null, "0.00123");

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance reports withdrawal %s completed without its hash or fee".formatted(order.withdrawOrderId())));
    }

    @Test
    void shouldCountACompletedWithdrawalWithoutItsFee() {
      // given
      var order = halfAnEth();
      stubHistory(order, WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, null);

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isInstanceOf(VenueWithdrawalStatus.Unusable.class);
    }

    @Test
    void shouldCountAnUnknownStatus() {
      // given
      var order = halfAnEth();
      stubHistory(order, 7, null, null);

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance reports withdrawal %s with unknown status 7".formatted(order.withdrawOrderId())));
    }

    @Test
    void shouldCountAWithdrawalListedInAnotherCoin() {
      // given
      var order = halfAnEth();
      stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(), List.of(withdrawalRecord("USDT", "ETH",
        order.withdrawOrderId(), "0.5", WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, "1")));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance lists withdrawal %s in USDT, not ETH".formatted(order.withdrawOrderId())));
    }

    @Test
    void shouldCountTwoWithdrawalsUnderOneWithdrawOrderId() {
      // given
      var order = halfAnEth();
      var listed = withdrawalRecord("ETH", "ETH", order.withdrawOrderId(), "0.5", WITHDRAWAL_COMPLETED,
        WITHDRAWAL_TX_ID, "0.00123");
      stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(), List.of(listed, listed));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance lists 2 withdrawals under withdrawal " + order.withdrawOrderId()));
    }

    @Test
    void shouldCountARefusalOfThisWithdrawalsQuery() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().refuses(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), -1102,
        "A mandatory parameter was not sent");

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(
        new VenueWithdrawalStatus.Unusable("Binance refused the history query with 400 and code -1102"));
    }

    @Test
    void shouldCountAnAnswerNamingAnotherWithdrawal() {
      // given
      var order = halfAnEth();
      stubs.stubWithdrawHistory("ETH", order.withdrawOrderId(), List.of(withdrawalRecord("ETH", "ETH",
        "another-withdrawal", "0.5", WITHDRAWAL_COMPLETED, WITHDRAWAL_TX_ID, "0.00123")));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance answered a query for withdrawal %s with another withdrawal".formatted(order.withdrawOrderId())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[null]"})
    void shouldReportAnAnswerThatSaysNothingAsVenueWide(String body) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), body);

      // when / then
      assertThatThrownBy(() -> adapter(SOON_AFTER).status(order, FIRST_ATTEMPT))
        .isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance gave no readable history for withdrawal " + order.withdrawOrderId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html><body>Down for maintenance</body></html>", "{\"code\": -1000, \"msg\": \"x\"}",
      "[{\"id\": \"x\", \"status\":", "[\"x\"]"})
    void shouldReportAnAnswerThatCannotBeReadAsAListAsVenueWide(String body) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), body);

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).status(order, FIRST_ATTEMPT));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueUnavailableException.class);
    }

    @Test
    void shouldReportAMaintenancePageAsVenueWide() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), "text/html",
        "<html><body>Down for maintenance</body></html>");

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).status(order, FIRST_ATTEMPT));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueUnavailableException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"six\"", "{}", "[]", "6.5", "true"})
    void shouldCountAWithdrawalWhoseStatusCannotBeRead(String status) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()),
        historyListing(order, status, "\"0.00123\""));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance lists withdrawal %s with a status that cannot be read".formatted(order.withdrawOrderId())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"not-a-number\"", "{}", "[]", "true"})
    void shouldCountACompletedWithdrawalWhoseFeeCannotBeRead(String fee) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()),
        historyListing(order, "6", fee));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Unusable(
        "Binance reports withdrawal %s completed without its hash or fee".formatted(order.withdrawOrderId())));
    }

    @Test
    void shouldReadAFeeGivenAsANumber() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()),
        historyListing(order, "6", "0.00123"));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Completed(WITHDRAWAL_TX_ID, new BigDecimal("0.00123")));
    }

    @Test
    void shouldReportAPendingWithdrawalWhoseFeeCannotBeReadAsPending() {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().answersWithBody(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()),
        historyListing(order, "4", "\"not-a-number\""));

      // when
      var reported = adapter(SOON_AFTER).status(order, FIRST_ATTEMPT);

      // then
      assertThat(reported).isEqualTo(new VenueWithdrawalStatus.Pending());
    }

    private static String historyListing(WithdrawalOrder order, String status, String fee) {
      return """
        [{"id": "%s", "withdrawOrderId": "%s", "coin": "ETH", "status": %s, "txId": "%s", "transactionFee": %s}]
        """.formatted(WITHDRAWAL_ID, order.withdrawOrderId(), status, WITHDRAWAL_TX_ID, fee);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1021, -1022, -1002, -1000})
    void shouldReportARefusalNotAboutTheQuerysParametersAsVenueWide(int code) {
      // given
      var order = halfAnEth();
      stubs.withdrawHistory().refuses(new WithdrawHistoryRequest("ETH", order.withdrawOrderId()), code, "Refused");

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).status(order, FIRST_ATTEMPT));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueRefusedException.class);
    }

    @Test
    void shouldReportARateLimitAsVenueWide() {
      // given
      stubs.withdrawHistory().answersEveryRequestWith(HttpStatus.TOO_MANY_REQUESTS);

      // when
      var thrown = catchThrowable(() -> adapter(SOON_AFTER).status(halfAnEth(), FIRST_ATTEMPT));

      // then
      assertThat(thrown).isExactlyInstanceOf(VenueUnavailableException.class)
        .hasMessage("Binance limited our request rate with 429");
    }
  }
}
