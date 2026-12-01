package com.cryptoswap.compliance.application.controller.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.BusinessTest;
import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClientAutoConfiguration;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

class RecipientAddressScreeningBusinessTest extends BusinessTest {

  // What exchange-service is answered, and what the compliance record then holds for the Exchange.
  private record Outcome(List<ScreeningDecisionResponse> answers, List<RecordedScreening> record) {
  }

  // A compliance record entry without its time, which the service takes from its own clock.
  private record RecordedScreening(UUID exchangeId, String asset, String address, String result, String decision) {

    static RecordedScreening of(AddressScreening screening) {
      return new RecordedScreening(screening.exchangeId(), screening.asset().name(), screening.address(),
        screening.result().name(), screening.decision().name());
    }
  }

  private final ComplianceRecordRepository complianceRecord;

  @Autowired
  RecipientAddressScreeningBusinessTest(@LocalServerPort int port, ComplianceRecordRepository complianceRecord) {
    super(port);
    this.complianceRecord = complianceRecord;
  }

  @Test
  void shouldProceedWithAClearRecipientAddress() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "LOW"));
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.PROCEED)),
      List.of(new RecordedScreening(exchangeId, "BTC", SOME_BTC_ADDRESS, "CLEAR", "PROCEED")));

    // when
    var answer = client.screenRecipientAddress(recipientAddressScreeningRequestBuilder()
      .exchangeId(exchangeId).asset(Asset.BTC).address(SOME_BTC_ADDRESS).build());

    // then
    assertThat(new Outcome(List.of(answer), recordOf(exchangeId))).usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(1, didit);
  }

  @Test
  void shouldRefuseAFlaggedRecipientAddressAndAnswerARetryFromTheRecord() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(true, "CRITICAL"));
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId).build();
    var refused = new ScreeningDecisionResponse(exchangeId, Decision.REFUSE);
    var expected = new Outcome(
      List.of(refused, refused),
      List.of(new RecordedScreening(exchangeId, "USDT", SOME_ETH_ADDRESS, "FLAGGED", "REFUSE")));

    // when
    var first = client.screenRecipientAddress(request);
    var retried = client.screenRecipientAddress(request);

    // then
    assertThat(new Outcome(List.of(first, retried), recordOf(exchangeId))).usingRecursiveComparison()
      .isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(1, didit);
  }

  @Test
  void shouldRefuseWhileDiditIsUnavailableAndScreenAgainOnRetry() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId).asset(Asset.ETH)
      .build();
    diditStubs.stubWalletScreening(didit, HttpStatus.BAD_GATEWAY);
    var first = client.screenRecipientAddress(request);
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "MEDIUM"));
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.REFUSE),
        new ScreeningDecisionResponse(exchangeId, Decision.PROCEED)),
      List.of(new RecordedScreening(exchangeId, "ETH", SOME_ETH_ADDRESS, "UNAVAILABLE", "REFUSE"),
        new RecordedScreening(exchangeId, "ETH", SOME_ETH_ADDRESS, "CLEAR", "PROCEED")));

    // when
    var retried = client.screenRecipientAddress(request);

    // then
    assertThat(new Outcome(List.of(first, retried), recordOf(exchangeId))).usingRecursiveComparison()
      .isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(2, didit);
  }

  // Didit's connect and read timeouts together stay under the client's read timeout, so the caller gets the
  // policy's decision rather than a timeout of its own (ADR-0019).
  @Test
  void shouldRefuseAndRecordUnavailableWhenDiditIsTooSlow() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreeningDelayed(didit, WalletScreeningAnswer.screened(false, "LOW"),
      ComplianceServiceClientAutoConfiguration.READ_TIMEOUT);
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId).build();
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.REFUSE)),
      List.of(new RecordedScreening(exchangeId, "USDT", SOME_ETH_ADDRESS, "UNAVAILABLE", "REFUSE")));

    // when
    var answer = client.screenRecipientAddress(request);

    // then
    assertThat(new Outcome(List.of(answer), recordOf(exchangeId))).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAnswerAServerErrorAndRecordNothingWhenDiditRefusesOurCredentials() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, HttpStatus.UNAUTHORIZED);
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId).build();
    var expected = new Failure(500, Optional.of("CSW-CMP-0007"), Optional.of("Internal Server Error"), List.of());

    // when
    var thrown = catchThrowableOfType(ComplianceServiceException.class,
      () -> client.screenRecipientAddress(request));

    // then
    assertThat(new Failure(thrown.httpStatus(), thrown.error().map(ApiError::code),
      thrown.error().map(ApiError::message), recordOf(exchangeId)))
      .usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(1, didit);
  }

  private record Failure(int status, Optional<String> code, Optional<String> message,
    List<RecordedScreening> record) {
  }

  private List<RecordedScreening> recordOf(UUID exchangeId) {
    return complianceRecord.findByExchangeId(exchangeId).stream().map(RecordedScreening::of).toList();
  }
}
