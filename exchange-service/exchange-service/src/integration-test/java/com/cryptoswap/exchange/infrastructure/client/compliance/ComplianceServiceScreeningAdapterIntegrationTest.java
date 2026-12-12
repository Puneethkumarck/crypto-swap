package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.screeningLackingADecision;
import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.screeningNamingNoExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.NOT_JSON;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.OTHER_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.AddressScreening;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class ComplianceServiceScreeningAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String REFERENCE = SOME_EXCHANGE_ID + ":RECIPIENT_ADDRESS";
  private static final RecipientAddressScreeningRequest SCREEN_RECIPIENT = new RecipientAddressScreeningRequest(
    SOME_EXCHANGE_ID, com.cryptoswap.compliance.api.model.Asset.ETH, SOME_RECIPIENT_ADDRESS, REFERENCE);

  private final AddressScreening screening;

  @Autowired
  ComplianceServiceScreeningAdapterIntegrationTest(ObjectMapper objectMapper, AddressScreening screening) {
    super(objectMapper);
    this.screening = screening;
  }

  @ParameterizedTest
  @CsvSource({"PROCEED, PROCEED", "HOLD, HOLD", "REFUSE, REFUSE"})
  void shouldAnswerThePolicysDecision(Decision decision, ScreeningDecision expected) {
    // given
    complianceService.stubScreening(SCREEN_RECIPIENT, new ScreeningDecisionResponse(SOME_EXCHANGE_ID, decision));

    // when
    var actual = screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"BTC, BTC", "USDT, USDT", "USDC, USDC"})
  void shouldNameEachAssetAsComplianceServiceDoes(Asset asset, com.cryptoswap.compliance.api.model.Asset code) {
    // given
    complianceService.stubScreening(new RecipientAddressScreeningRequest(SOME_EXCHANGE_ID, code,
      SOME_RECIPIENT_ADDRESS, REFERENCE), new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.PROCEED));

    // when
    var actual = screening.screen(REFERENCE, SOME_EXCHANGE_ID, asset, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningDecision.PROCEED);
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceFails() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 500,
      complianceApiError("CSW-COM-0500", "Internal Server Error"));

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service answered 500");
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceGivesNoAnswer() {
    // given
    complianceService.stubScreeningFault(SCREEN_RECIPIENT);

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave no answer");
  }

  @ParameterizedTest
  @EnumSource(value = Fault.class, names = {"MALFORMED_RESPONSE_CHUNK", "RANDOM_DATA_THEN_CLOSE"})
  void shouldBeUnavailableWhenTheAnswerBreaksOff(Fault fault) {
    // given
    complianceService.stubScreeningFault(SCREEN_RECIPIENT, fault);

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave no answer");
  }

  @Test
  void shouldFailWhenComplianceServiceRefusesTheCall() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 400, complianceApiError("CSW-COM-0001", "Bad Request"));

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service refused the call with 400 CSW-COM-0001");
  }

  @Test
  void shouldFailWhenTheDecisionIsAboutAnotherExchange() {
    // given
    complianceService.stubScreening(SCREEN_RECIPIENT, new ScreeningDecisionResponse(OTHER_EXCHANGE_ID,
      Decision.PROCEED));

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a decision about another Exchange");
  }

  @Test
  void shouldScreenADecisionAboutAnotherExchangeOnce() {
    // given
    complianceService.stubScreening(SCREEN_RECIPIENT, new ScreeningDecisionResponse(OTHER_EXCHANGE_ID,
      Decision.PROCEED));

    // when
    var _ = catchThrowable(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(1);
  }

  @Test
  void shouldScreenARefusedCallOnce() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 400, complianceApiError("CSW-COM-0001", "Bad Request"));

    // when
    var _ = catchThrowable(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(1);
  }

  @Test
  void shouldBeUnavailableWhenTheAnswerHasNoDecision() {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, 200, screeningLackingADecision(SOME_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: an answer without a decision");
  }

  @Test
  void shouldFailWhenAnAnswerAboutAnotherExchangeHasNoDecision() {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, 200, screeningLackingADecision(OTHER_EXCHANGE_ID));

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a decision about another Exchange");
  }

  @Test
  void shouldBeUnavailableWhenTheAnswerNamesNoExchange() {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, 200, screeningNamingNoExchange());

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: no answer, or one without its Exchange");
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 300})
  void shouldBeUnavailableWhenTheAnswerIsNotJson(int status) {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, status, NOT_JSON);

    // when / then
    assertThatThrownBy(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: a %d with a body that cannot be read"
        .formatted(status));
  }

  @Test
  void shouldScreenAnAnswerWithoutADecisionThreeTimes() {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, 200, screeningLackingADecision(SOME_EXCHANGE_ID));

    // when
    var _ = catchThrowable(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(3);
  }

  @Test
  void shouldScreenAnAnswerThatIsNotJsonThreeTimes() {
    // given
    complianceService.stubScreeningBody(SCREEN_RECIPIENT, 200, NOT_JSON);

    // when
    var _ = catchThrowable(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(3);
  }

  @Test
  void shouldScreenThreeTimesWhenComplianceServiceFails() {
    // given
    complianceService.stubScreeningError(SCREEN_RECIPIENT, 500,
      complianceApiError("CSW-COM-0500", "Internal Server Error"));

    // when
    var _ = catchThrowable(() -> screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(3);
  }

  @Test
  void shouldAnswerTheDecisionWhenComplianceServiceRecovers() {
    // given
    complianceService.stubScreeningFailingOnceThen(SCREEN_RECIPIENT, 503,
      new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.PROCEED));

    // when
    var actual = screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(ScreeningDecision.PROCEED);
  }

  @Test
  void shouldScreenTwiceWhenComplianceServiceRecovers() {
    // given
    complianceService.stubScreeningFailingOnceThen(SCREEN_RECIPIENT, 503,
      new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.PROCEED));

    // when
    screening.screen(REFERENCE, SOME_EXCHANGE_ID, Asset.ETH, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(complianceService.screenings(SCREEN_RECIPIENT)).isEqualTo(2);
  }

  @ParameterizedTest
  @CsvSource({"PROCEED, PROCEED", "REFUSE, REFUSE"})
  void shouldScreenTheDestinationOfAnUnassignedDeposit(Decision decision, ScreeningDecision expected) {
    // given
    var depositId = UUID.randomUUID();
    var reference = depositId + ":RETURN_DESTINATION:U0123456789abcdef";
    complianceService.stubScreening(RecipientAddressScreeningRequest.forUnassignedDeposit(depositId,
      com.cryptoswap.compliance.api.model.Asset.ETH, SOME_RECIPIENT_ADDRESS, reference),
      new ScreeningDecisionResponse(null, decision, depositId));

    // when
    var actual = screening.screenForUnassignedDeposit(reference, depositId, Asset.ETH, SOME_RECIPIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseADecisionAboutAnotherUnassignedDeposit() {
    // given
    var depositId = UUID.randomUUID();
    var reference = depositId + ":RETURN_DESTINATION:U0123456789abcdef";
    complianceService.stubScreening(RecipientAddressScreeningRequest.forUnassignedDeposit(depositId,
      com.cryptoswap.compliance.api.model.Asset.ETH, SOME_RECIPIENT_ADDRESS, reference),
      new ScreeningDecisionResponse(null, Decision.PROCEED, UUID.randomUUID()));

    // when
    var thrown = catchThrowable(() -> screening.screenForUnassignedDeposit(reference, depositId, Asset.ETH,
      SOME_RECIPIENT_ADDRESS));

    // then
    assertThat(thrown).isInstanceOf(DependencyRefusedException.class);
  }
}
