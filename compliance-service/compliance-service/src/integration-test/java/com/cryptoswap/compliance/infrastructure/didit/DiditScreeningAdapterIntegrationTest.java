package com.cryptoswap.compliance.infrastructure.didit;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class DiditScreeningAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String ETH_ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  private static final String BTC_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";
  private static final WalletScreeningRequest ETH_REQUEST = new WalletScreeningRequest(ETH_ADDRESS, "ETH");

  private final ScreeningProvider adapter;

  @Autowired
  DiditScreeningAdapterIntegrationTest(ObjectMapper objectMapper, ScreeningProvider adapter) {
    super(objectMapper);
    this.adapter = adapter;
  }

  @ParameterizedTest
  @CsvSource({
    "BTC, " + BTC_ADDRESS + ", BTC",
    "ETH, " + ETH_ADDRESS + ", ETH",
    "USDT, " + ETH_ADDRESS + ", ETH",
    "USDC, " + ETH_ADDRESS + ", ETH"})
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
    var actual = adapter.screenAddress(Asset.USDT, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTreatAScreenedAnswerWithoutSeverityAsClear() {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, new WalletScreeningAnswer("SCREENED", null, null));

    // when
    var actual = adapter.screenAddress(Asset.ETH, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.CLEAR);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PENDING", "ERROR"})
  void shouldBeUnavailableWhenDiditDidNotScreen(String status) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, new WalletScreeningAnswer(status, true, "CRITICAL"));

    // when
    var actual = adapter.screenAddress(Asset.ETH, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 409, 422, 500, 502})
  void shouldBeUnavailableOnAnHttpError(int httpStatus) {
    // given
    diditStubs.stubWalletScreening(ETH_REQUEST, httpStatus);

    // when
    var actual = adapter.screenAddress(Asset.ETH, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @ParameterizedTest
  @ValueSource(strings = {"not json", ""})
  void shouldBeUnavailableOnAnUnreadableBody(String body) {
    // given
    diditStubs.stubWalletScreeningBody(ETH_REQUEST, body);

    // when
    var actual = adapter.screenAddress(Asset.ETH, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }

  @Test
  void shouldBeUnavailableWhenDiditIsTooSlow() {
    // given
    diditStubs.stubWalletScreeningDelayed(ETH_REQUEST, WalletScreeningAnswer.screened(false, "LOW"),
      Duration.ofSeconds(3));

    // when
    var actual = adapter.screenAddress(Asset.ETH, ETH_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningResult.UNAVAILABLE);
  }
}
