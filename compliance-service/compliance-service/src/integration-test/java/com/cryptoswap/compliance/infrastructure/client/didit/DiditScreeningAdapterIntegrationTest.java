package com.cryptoswap.compliance.infrastructure.client.didit;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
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

@ExtendWith(OutputCaptureExtension.class)
class DiditScreeningAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final WalletScreeningRequest ETH_REQUEST = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");

  private final ScreeningProvider adapter;

  @Autowired
  DiditScreeningAdapterIntegrationTest(ObjectMapper objectMapper, ScreeningProvider adapter) {
    super(objectMapper);
    this.adapter = adapter;
  }

  @ParameterizedTest
  @CsvSource({
    "BTC, " + SOME_BTC_ADDRESS + ", BTC",
    "ETH, " + SOME_ETH_ADDRESS + ", ETH",
    "USDT, " + SOME_ETH_ADDRESS + ", ETH",
    "USDC, " + SOME_ETH_ADDRESS + ", ETH"})
  void shouldSendTheAddressOnTheNetworkOfItsAsset(Asset asset, String address, String blockchain) {
    // given
    var request = new WalletScreeningRequest(address, blockchain);
    diditStubs.stubWalletScreening(request, WalletScreeningAnswer.screened(false, "LOW"));

    // when
    var actual = adapter.screenAddress(asset, address);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.CLEAR);
    diditStubs.verifyWalletScreeningCalls(1, request);
  }

  @ParameterizedTest
  @CsvSource({
    "true, LOW, FLAGGED",
    "true, UNKNOWN, FLAGGED",
    "false, HIGH, FLAGGED",
    "false, CRITICAL, FLAGGED",
    "false, UNKNOWN, CLEAR",
    "false, LOW, CLEAR",
    "false, MEDIUM, CLEAR"})
  void shouldMapAScreenedAnswer(boolean sanctionsHit, String severity, ScreeningResult expected) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, WalletScreeningAnswer.screened(sanctionsHit, severity));

    // when
    var actual = adapter.screenAddress(Asset.USDT, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(value = {
    "null, null",
    "null, LOW",
    "false, null",
    "false, SEVERE",
    "false, low",
    "true, null"}, nullValues = "null")
  void shouldBeUnavailableWhenAScreenedAnswerHasNoUsableVerdict(Boolean sanctionsHit, String severity) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, WalletScreeningAnswer.answer("SCREENED", sanctionsHit, severity));

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PENDING", "ERROR"})
  void shouldBeUnavailableWhenDiditDidNotScreen(String status) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, WalletScreeningAnswer.answer(status, true, "CRITICAL"));

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // ADR-0019: a vendor that fails, limits or bans us is unavailable.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"TOO_MANY_REQUESTS", "I_AM_A_TEAPOT", "INTERNAL_SERVER_ERROR",
    "BAD_GATEWAY", "SERVICE_UNAVAILABLE", "GATEWAY_TIMEOUT"})
  void shouldBeUnavailableWhenDiditFailsOrLimitsUs(HttpStatus status) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, status);

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // ADR-0019: any other 4xx answers a request built from our configuration, so it is not a screening result.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNAUTHORIZED", "FORBIDDEN", "NOT_FOUND", "CONFLICT",
    "UNPROCESSABLE_CONTENT"})
  void shouldThrowWhenDiditRefusesOurRequest(HttpStatus status) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, status);

    // when
    var thrown = catchThrowable(() -> adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS));

    // then
    assertThat(thrown).isInstanceOf(ScreeningProviderClientException.class)
      .hasMessage("The screening provider refused the request with %d".formatted(status.value()));
  }

  // A 403: the JDK HTTP client behind Feign gives no body for a 401 to a POST, so only its status is logged.
  @Test
  void shouldLogDiditsRefusalAtErrorWithoutTheApiKey(CapturedOutput output) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, HttpStatus.FORBIDDEN);

    // when
    var thrown = catchThrowable(() -> adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS));

    // then
    assertThat(thrown).isInstanceOf(ScreeningProviderClientException.class);
    assertThat(output.getOut())
      .contains("ERROR")
      .contains("Didit refused the wallet screening for ETH with 403: {\"detail\":\"stubbed error\"}")
      .doesNotContain(DiditStubs.API_KEY);
  }

  @ParameterizedTest
  @ValueSource(strings = {"not json", "", "{\"status\": \"SCREENED\", \"sanctions_hit\": \"maybe\"}"})
  void shouldBeUnavailableOnAnUnreadableBody(String body) {
    // given
    diditStubs.stubWalletScreeningBody(ETH_REQUEST, body);

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  // ADR-0019: a vendor that cannot be reached is unavailable.
  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"CONNECTION_RESET_BY_PEER", "EMPTY_RESPONSE",
    "RANDOM_DATA_THEN_CLOSE"})
  void shouldBeUnavailableWhenTheConnectionToDiditBreaks(Fault fault) {
    // given
    diditStubs.stubWalletScreeningFault(ETH_REQUEST, fault);

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
    diditStubs.verifyWalletScreeningCalls(1, ETH_REQUEST);
  }

  @Test
  void shouldBeUnavailableWhenDiditIsTooSlowAndCallItOnce() {
    // given
    diditStubs.stubWalletScreeningDelayed(ETH_REQUEST, WalletScreeningAnswer.screened(false, "LOW"),
      Duration.ofSeconds(3));

    // when
    var actual = adapter.screenAddress(Asset.ETH, SOME_ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
    diditStubs.verifyWalletScreeningCalls(1, ETH_REQUEST);
  }
}
