package com.cryptoswap.compliance.infrastructure.client.didit;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.ProviderResult;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningRequest;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

// The Didit adapter's deposit screening, against Didit's transaction API on WireMock.
@ExtendWith(OutputCaptureExtension.class)
class DiditTransactionScreeningIntegrationTest extends FullContextIntegrationTest {

  private static final DepositTransaction USDT_DEPOSIT = new DepositTransaction(SOME_DEPOSIT_ADDRESS,
    SOME_TRANSACTION_HASH, new CryptoAmount(new BigDecimal("250.125"), Asset.USDT));
  private static final TransactionScreeningRequest USDT_REQUEST = new TransactionScreeningRequest(
    SOME_EXCHANGE_ID.toString(), SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "250.125", "USDT", "ETH");

  private final ScreeningProvider adapter;

  @Autowired
  DiditTransactionScreeningIntegrationTest(ObjectMapper objectMapper, ScreeningProvider adapter) {
    super(objectMapper);
    this.adapter = adapter;
  }

  @ParameterizedTest
  @CsvSource({
    "BTC, " + SOME_BTC_ADDRESS + ", 0.00000001, BTC",
    "ETH, " + SOME_DEPOSIT_ADDRESS + ", 1.000000000000000001, ETH",
    "USDT, " + SOME_DEPOSIT_ADDRESS + ", 250.125, ETH",
    "USDC, " + SOME_DEPOSIT_ADDRESS + ", 1000000, ETH"})
  void shouldSendAnInboundDepositOnTheNetworkOfItsAsset(Asset asset, String address, String amount, String chain) {
    // given
    var request = new TransactionScreeningRequest(SOME_EXCHANGE_ID.toString(), address, SOME_TRANSACTION_HASH,
      amount, asset.coin(), chain);
    diditStubs.stubTransactionScreening(request, TransactionScreeningAnswer.screened("APPROVED", "LOW"));
    var deposit = new DepositTransaction(address, SOME_TRANSACTION_HASH,
      new CryptoAmount(new BigDecimal(amount), asset));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, deposit);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.CLEAR);
    diditStubs.verifyTransactionScreeningCalls(1, request);
  }

  @ParameterizedTest
  @CsvSource({
    "APPROVED, HIGH, FLAGGED",
    "APPROVED, CRITICAL, FLAGGED",
    "IN_REVIEW, CRITICAL, FLAGGED",
    "DECLINED, LOW, FLAGGED",
    "DECLINED, UNKNOWN, FLAGGED",
    "APPROVED, UNKNOWN, CLEAR",
    "APPROVED, LOW, CLEAR",
    "APPROVED, MEDIUM, CLEAR",
    "IN_REVIEW, MEDIUM, FLAGGED",
    "AWAITING_USER, LOW, FLAGGED"})
  void shouldMapACompletedTransactionScreening(String status, String severity, ScreeningResult expected) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.screened(status, severity));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(value = {
    "TRANSACTION_SCREENING, PENDING, CRITICAL",
    "TRANSACTION_SCREENING, ERROR, LOW",
    "TRANSACTION_SCREENING, FAILED, LOW",
    "TRANSACTION_SCREENING, null, LOW",
    "TRANSACTION_SCREENING, COMPLETED, null",
    "TRANSACTION_SCREENING, COMPLETED, SEVERE",
    "TRANSACTION_SCREENING, COMPLETED, low",
    "WALLET_SCREENING, COMPLETED, LOW",
    "null, COMPLETED, LOW"}, nullValues = "null")
  void shouldBeUnavailableWithoutACompletedTransactionScreening(String resultType, String status,
    String severity) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST,
      TransactionScreeningAnswer.answer("APPROVED", List.of(ProviderResult.of(resultType, status, severity))));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // No screening result at all, whatever the transaction's status: not a verdict.
  @ParameterizedTest
  @ValueSource(strings = {"APPROVED", "IN_REVIEW", "AWAITING_USER"})
  void shouldBeUnavailableWhenDiditReturnsNoProviderResult(String status) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer(status, List.of()));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // Didit declined the transaction: a flag, whether or not its screening has finished.
  @Test
  void shouldFlagADeclinedTransactionWithoutAScreeningResult() {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer("DECLINED", List.of(
      ProviderResult.transactionScreening("PENDING", null))));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.FLAGGED);
  }

  @Test
  void shouldBeUnavailableWithoutATransactionStatus() {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer(null,
      List.of(ProviderResult.transactionScreening("COMPLETED", "LOW"))));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // Two transaction screenings: a flag from either counts; otherwise both must have completed.
  @ParameterizedTest
  @CsvSource({
    "COMPLETED, LOW, COMPLETED, CRITICAL, FLAGGED",
    "COMPLETED, CRITICAL, COMPLETED, LOW, FLAGGED",
    "COMPLETED, LOW, COMPLETED, MEDIUM, CLEAR",
    "COMPLETED, LOW, PENDING, LOW, UNAVAILABLE",
    "PENDING, LOW, COMPLETED, CRITICAL, FLAGGED",
    "COMPLETED, HIGH, COMPLETED, SEVERE, FLAGGED",
    "COMPLETED, LOW, COMPLETED, SEVERE, UNAVAILABLE"})
  void shouldTakeTheWorstOfSeveralTransactionScreenings(String firstStatus, String firstSeverity,
    String secondStatus, String secondSeverity, ScreeningResult expected) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer("APPROVED", List.of(
      ProviderResult.transactionScreening(firstStatus, firstSeverity),
      ProviderResult.transactionScreening(secondStatus, secondSeverity))));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldBeUnavailableWhenDiditOmitsTheProviderResults() {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer("APPROVED", null));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @Test
  void shouldReadTheTransactionScreeningAmongOtherProviderResults() {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, TransactionScreeningAnswer.answer("APPROVED", List.of(
      ProviderResult.of("WALLET_SCREENING", "COMPLETED", "LOW"),
      ProviderResult.transactionScreening("COMPLETED", "HIGH"))));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.FLAGGED);
  }

  // ADR-0019: a vendor that fails, limits or bans us is unavailable.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"TOO_MANY_REQUESTS", "I_AM_A_TEAPOT", "INTERNAL_SERVER_ERROR",
    "SERVICE_UNAVAILABLE"})
  void shouldBeUnavailableWhenDiditFailsOrLimitsUs(HttpStatus status) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, status);

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // ADR-0019: any other 4xx answers a request built from our configuration, so it is not a screening result.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNAUTHORIZED", "FORBIDDEN", "NOT_FOUND", "CONFLICT",
    "UNPROCESSABLE_CONTENT"})
  void shouldThrowWhenDiditRefusesOurRequest(HttpStatus status) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, status);

    // when
    var thrown = catchThrowable(() -> adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT));

    // then
    assertThat(thrown).isInstanceOf(ScreeningProviderClientException.class)
      .hasMessage("The screening provider refused the request with %d".formatted(status.value()));
  }

  @Test
  void shouldLogDiditsRefusalAtErrorWithoutTheApiKey(CapturedOutput output) {
    // given
    diditStubs.stubTransactionScreening(USDT_REQUEST, HttpStatus.FORBIDDEN);

    // when
    var thrown = catchThrowable(() -> adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT));

    // then
    assertThat(thrown).isInstanceOf(ScreeningProviderClientException.class);
    assertThat(output.getOut())
      .contains("ERROR")
      .contains("Didit refused the transaction screening for USDT with 403: {\"detail\":\"stubbed error\"}")
      .doesNotContain(DiditStubs.API_KEY);
  }

  @ParameterizedTest
  @ValueSource(strings = {"not json", "", "{\"status\": \"APPROVED\", \"provider_results\": \"none\"}"})
  void shouldBeUnavailableOnAnUnreadableBody(String body) {
    // given
    diditStubs.stubTransactionScreeningBody(USDT_REQUEST, body);

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @Test
  void shouldBeUnavailableWhenTheConnectionToDiditBreaks() {
    // given
    diditStubs.stubTransactionScreeningFault(USDT_REQUEST, Fault.CONNECTION_RESET_BY_PEER);

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
    diditStubs.verifyTransactionScreeningCalls(1, USDT_REQUEST);
  }

  @Test
  void shouldBeUnavailableWhenDiditIsTooSlowAndCallItOnce() {
    // given
    diditStubs.stubTransactionScreeningDelayed(USDT_REQUEST, TransactionScreeningAnswer.screened("APPROVED", "LOW"),
      Duration.ofSeconds(2));

    // when
    var actual = adapter.screenDeposit(SOME_EXCHANGE_ID, USDT_DEPOSIT);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
    diditStubs.verifyTransactionScreeningCalls(1, USDT_REQUEST);
  }
}
