package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.RecipientScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

class ComplianceServiceScreeningAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final RecipientAddressScreeningRequest SCREEN_RECIPIENT = new RecipientAddressScreeningRequest(
    SOME_EXCHANGE_ID, com.cryptoswap.compliance.api.model.Asset.ETH, SOME_RECIPIENT_ADDRESS);

  private final RecipientScreening screening;

  @Autowired
  ComplianceServiceScreeningAdapterIntegrationTest(ObjectMapper objectMapper, RecipientScreening screening) {
    super(objectMapper);
    this.screening = screening;
  }

  @ParameterizedTest
  @CsvSource({"PROCEED, PROCEED", "HOLD, HOLD", "REFUSE, REFUSE"})
  void shouldAnswerThePolicysDecision(Decision decision, ScreeningDecision expected) {
    // given
    complianceService.stubScreening(SCREEN_RECIPIENT, new ScreeningDecisionResponse(SOME_EXCHANGE_ID, decision));

    // when
    var actual = screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"BTC, BTC", "USDT, USDT", "USDC, USDC"})
  void shouldNameEachAssetAsComplianceServiceDoes(Asset asset, com.cryptoswap.compliance.api.model.Asset code) {
    // given
    complianceService.stubScreening(new RecipientAddressScreeningRequest(SOME_EXCHANGE_ID, code,
      SOME_RECIPIENT_ADDRESS), new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.PROCEED));

    // when
    var actual = screening.screen(SOME_EXCHANGE_ID, asset, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningDecision.PROCEED);
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceFails() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 500,
      complianceApiError("CSW-COM-0500", "Internal Server Error"));

    // when / then
    assertThatThrownBy(() -> screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service answered 500");
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceGivesNoAnswer() {
    // given
    complianceService.stubScreeningFault(SCREEN_RECIPIENT);

    // when / then
    assertThatThrownBy(() -> screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave no answer");
  }

  // Headers that came, then a body that broke off: compliance-service gave no answer, whatever the
  // status of the headers.
  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"MALFORMED_RESPONSE_CHUNK", "RANDOM_DATA_THEN_CLOSE"})
  void shouldBeUnavailableWhenTheAnswerBreaksOff(Fault fault) {
    // given
    complianceService.stubScreeningFault(SCREEN_RECIPIENT, fault);

    // when / then
    assertThatThrownBy(() -> screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave no answer");
  }

  @Test
  void shouldFailWhenComplianceServiceRefusesTheCall() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 400, complianceApiError("CSW-COM-0001", "Bad Request"));

    // when / then
    assertThatThrownBy(() -> screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service refused the call with 400 CSW-COM-0001");
  }

  @Test
  void shouldFailWhenTheDecisionIsAboutAnotherExchange() {
    // given
    complianceService.stubScreening(SCREEN_RECIPIENT, new ScreeningDecisionResponse(
      UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110"), Decision.PROCEED));

    // when / then
    assertThatThrownBy(() -> screening.screen(SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a decision about another Exchange, or "
        + "none");
  }
}
