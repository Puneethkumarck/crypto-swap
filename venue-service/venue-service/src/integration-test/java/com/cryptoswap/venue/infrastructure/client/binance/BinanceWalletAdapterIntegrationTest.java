package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.CREDITED_NOT_WITHDRAWABLE;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.PENDING;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.REJECTED;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.SUCCESS;
import static com.cryptoswap.venue.test.stubs.binance.BinanceStubs.deposit;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.VenueDeposits;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.funding.FundingAddressProvider;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

// The wallet adapter as the service wires it: its Feign client, request signing, timeouts and retries.
class BinanceWalletAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String ADDRESS_PATH = "/sapi/v1/capital/deposit/address";
  private static final String HISTORY_PATH = "/sapi/v1/capital/deposit/hisrec";
  private static final String HASH = "0x5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b22060";
  private static final Instant REQUESTED_AT = Instant.parse("2026-11-30T10:00:00Z");

  private final BinanceStubs stubs;
  private final FundingAddressProvider fundingAddresses;
  private final VenueDeposits deposits;

  @Autowired
  BinanceWalletAdapterIntegrationTest(ObjectMapper objectMapper, FundingAddressProvider fundingAddresses,
    VenueDeposits deposits) {
    super(objectMapper);
    this.stubs = new BinanceStubs(objectMapper, WireMockHolder.server());
    this.fundingAddresses = fundingAddresses;
    this.deposits = deposits;
  }

  @Test
  void shouldAskForEachAssetsAddressOnItsOwnNetwork() {
    // given
    stubs.stubFundingAddresses();

    // when
    var actual = List.of(Asset.values()).stream().map(fundingAddresses::fundingAddress).toList();

    // then
    assertThat(actual).containsExactly(
      new FundingAddress(Asset.BTC, BinanceStubs.BTC_FUNDING_ADDRESS),
      new FundingAddress(Asset.ETH, BinanceStubs.ETH_FUNDING_ADDRESS),
      new FundingAddress(Asset.USDT, BinanceStubs.ETH_FUNDING_ADDRESS),
      new FundingAddress(Asset.USDC, BinanceStubs.ETH_FUNDING_ADDRESS));
  }

  @Test
  void shouldRefuseAnAddressThatNeedsATag() {
    // given
    stubs.depositAddress().respondsWith(new DepositAddressRequest("ETH", "ETH"),
      new DepositAddressResponse(BinanceStubs.ETH_FUNDING_ADDRESS, "ETH", "101764890", ""));

    // when / then
    assertThatThrownBy(() -> fundingAddresses.fundingAddress(Asset.ETH))
      .isExactlyInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave a deposit address for ETH on ETH that needs a tag");
  }

  @Test
  void shouldRefuseAnEmptyAddress() {
    // given
    stubs.depositAddress().respondsWith(new DepositAddressRequest("BTC", "BTC"),
      new DepositAddressResponse("", "BTC", "", ""));

    // when / then
    assertThatThrownBy(() -> fundingAddresses.fundingAddress(Asset.BTC))
      .isExactlyInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave no deposit address for BTC on BTC");
  }

  @Test
  void shouldRefuseAnotherCoinsAddress() {
    // given
    stubs.depositAddress().respondsWith(new DepositAddressRequest("USDC", "ETH"),
      new DepositAddressResponse(BinanceStubs.ETH_FUNDING_ADDRESS, "ETH", "", ""));

    // when / then
    assertThatThrownBy(() -> fundingAddresses.fundingAddress(Asset.USDC))
      .isExactlyInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance gave a deposit address for ETH, asked for USDC");
  }

  @Test
  void shouldTryTheAddressThreeTimesWhenBinanceAnswersAServerError() {
    // given
    stubs.depositAddress().answersEveryRequestWith(HttpStatus.SERVICE_UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> fundingAddresses.fundingAddress(Asset.ETH)).isInstanceOf(VenueServerException.class);
    WireMockHolder.server().verify(3, getRequestedFor(urlPathEqualTo(ADDRESS_PATH)));
  }

  @Test
  void shouldReportARefusalOfOurCredentialsWithoutRetrying() {
    // given
    stubs.depositAddress().answersEveryRequestWith(HttpStatus.UNAUTHORIZED);

    // when / then
    assertThatThrownBy(() -> fundingAddresses.fundingAddress(Asset.ETH)).isInstanceOf(VenueRefusedException.class);
    WireMockHolder.server().verify(1, getRequestedFor(urlPathEqualTo(ADDRESS_PATH)));
  }

  @ParameterizedTest
  @ValueSource(ints = {SUCCESS, CREDITED_NOT_WITHDRAWABLE})
  void shouldReportACreditedDeposit(int status) {
    // given
    stubs.stubDepositHistory("USDT", HASH, List.of(deposit("USDT", "ETH", HASH, status, "1250.50")));

    // when
    var actual = deposits.deposit(Asset.USDT, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Credited(new BigDecimal("1250.50")));
  }

  @Test
  void shouldReportACreditedEntryWithNoAmountAsUnusable() {
    // given
    stubs.stubDepositHistory("USDT", HASH, List.of(deposit("USDT", "ETH", HASH, SUCCESS, null)));

    // when
    var actual = deposits.deposit(Asset.USDT, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Unusable("Binance lists a credited deposit of USDT with no amount"));
  }

  @ParameterizedTest
  @ValueSource(ints = {PENDING, REJECTED})
  void shouldReportADepositNotYetCreditedAsPending(int status) {
    // given
    stubs.stubDepositHistory("ETH", HASH, List.of(deposit("ETH", "ETH", HASH, status, "1")));

    // when
    var actual = deposits.deposit(Asset.ETH, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Pending());
  }

  @Test
  void shouldReportAnUnlistedDepositAsPending() {
    // given
    stubs.stubDepositHistory("ETH", HASH, List.of());

    // when
    var actual = deposits.deposit(Asset.ETH, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Pending());
  }

  @Test
  void shouldIgnoreEntriesForAnotherNetworkOrHash() {
    // given
    stubs.stubDepositHistory("USDT", HASH, List.of(
      deposit("USDT", "TRX", HASH, SUCCESS, "10"),
      deposit("USDT", "ETH", "0x" + "00".repeat(32), SUCCESS, "10")));

    // when
    var actual = deposits.deposit(Asset.USDT, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Pending());
  }

  @Test
  void shouldIgnoreEntriesForAnotherCoin() {
    // given
    stubs.stubDepositHistory("USDC", HASH, List.of(deposit("USDT", "ETH", HASH, SUCCESS, "10")));

    // when
    var actual = deposits.deposit(Asset.USDC, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Pending());
  }

  @Test
  void shouldMatchTheHashIgnoringCase() {
    // given
    var sameHashInCapitals = "0x5C504ED432CB51138BCF09AA5E8A410DD4A1E204EF84BFED1BE16DFBA1B22060";
    stubs.stubDepositHistory("ETH", HASH, List.of(deposit("ETH", "ETH", sameHashInCapitals, SUCCESS, "0.5")));

    // when
    var actual = deposits.deposit(Asset.ETH, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Credited(new BigDecimal("0.5")));
  }

  @Test
  void shouldAddEveryCreditedEntryOfTheTransaction() {
    // given
    stubs.stubDepositHistory("BTC", HASH, List.of(
      deposit("BTC", "BTC", HASH, SUCCESS, "0.25"),
      deposit("BTC", "BTC", HASH, SUCCESS, "0.5")));

    // when
    var actual = deposits.deposit(Asset.BTC, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Credited(new BigDecimal("0.75")));
  }

  @Test
  void shouldWaitWhileAnyEntryOfTheTransactionIsNotCredited() {
    // given
    stubs.stubDepositHistory("BTC", HASH, List.of(
      deposit("BTC", "BTC", HASH, SUCCESS, "0.25"),
      deposit("BTC", "BTC", HASH, PENDING, "0.5")));

    // when
    var actual = deposits.deposit(Asset.BTC, HASH, REQUESTED_AT);

    // then
    assertThat(actual).isEqualTo(new VenueDeposit.Pending());
  }

  @Test
  void shouldAskWithinAWindowFromAWeekBeforeTheRequest() {
    // given
    stubs.stubDepositHistory("ETH", HASH, List.of());

    // when
    deposits.deposit(Asset.ETH, HASH, REQUESTED_AT);

    // then
    var request = WireMockHolder.server().findAll(getRequestedFor(urlPathEqualTo(HISTORY_PATH))).getFirst();
    var start = Long.parseLong(request.queryParameter("startTime").firstValue());
    var end = Long.parseLong(request.queryParameter("endTime").firstValue());
    assertThat(start).isEqualTo(REQUESTED_AT.minus(Duration.ofDays(7)).toEpochMilli());
    assertThat(end - start).isPositive().isLessThan(Duration.ofDays(90).toMillis());
  }

  @Test
  void shouldReportARateLimitAsUnavailable() {
    // given
    stubs.depositHistory().answersEveryRequestWith(HttpStatus.TOO_MANY_REQUESTS);

    // when / then
    assertThatThrownBy(() -> deposits.deposit(Asset.ETH, HASH, REQUESTED_AT))
      .isExactlyInstanceOf(VenueUnavailableException.class);
  }
}
