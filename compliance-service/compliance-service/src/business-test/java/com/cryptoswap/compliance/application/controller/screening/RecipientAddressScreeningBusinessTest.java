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
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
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

  private record Outcome(List<ScreeningDecisionResponse> answers, List<RecordedScreening> record) {
  }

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
      .exchangeId(exchangeId).reference(exchangeId + ":RECIPIENT_ADDRESS").asset(Asset.BTC).address(SOME_BTC_ADDRESS)
      .build());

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
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();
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
  void shouldScreenTheSameAddressAgainUnderANewReference() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "LOW"));
    var atCreation = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":REFUND_ADDRESS:CREATION").build();
    client.screenRecipientAddress(atCreation);
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(true, "CRITICAL"));
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.REFUSE)),
      List.of(new RecordedScreening(exchangeId, "USDT", SOME_ETH_ADDRESS, "CLEAR", "PROCEED"),
        new RecordedScreening(exchangeId, "USDT", SOME_ETH_ADDRESS, "FLAGGED", "REFUSE")));

    // when
    var later = client.screenRecipientAddress(atCreation.toBuilder()
      .reference(exchangeId + ":REFUND_ADDRESS:G0123456789abcdef").build());

    // then
    assertThat(new Outcome(List.of(later), recordOf(exchangeId))).usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(2, didit);
  }

  @Test
  void shouldScreenTheReturnDestinationOfAnUnassignedDepositOnceUnderItsReference() {
    // given
    var depositId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "LOW"));
    var request = RecipientAddressScreeningRequest.forUnassignedDeposit(depositId, Asset.BTC, SOME_BTC_ADDRESS,
      depositId + ":RETURN_DESTINATION:U0123456789abcdef");
    var expected = List.of(new ScreeningDecisionResponse(null, Decision.PROCEED, depositId),
      new ScreeningDecisionResponse(null, Decision.PROCEED, depositId));

    // when
    var actual = List.of(client.screenRecipientAddress(request), client.screenRecipientAddress(request));

    // then
    assertThat(actual).isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(1, didit);
  }

  @Test
  void shouldRefuseAReferenceOnRecordForAnotherAddressAndRecordNothing() {
    // given
    var exchangeId = UUID.randomUUID();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(false, "LOW"));
    var first = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":REFUND_ADDRESS:G0123456789abcdef").build();
    client.screenRecipientAddress(first);
    var other = first.toBuilder().asset(Asset.BTC).address(SOME_BTC_ADDRESS).build();
    var expected = new Failure(422, Optional.of("CSW-CMP-0008"), Optional.of(("Reference %s is on record for "
      + "another address of Exchange %s, not this one of Exchange %s").formatted(first.reference(), exchangeId,
        exchangeId)),
      List.of(new RecordedScreening(exchangeId, "USDT", SOME_ETH_ADDRESS, "CLEAR", "PROCEED")));

    // when
    var thrown = catchThrowableOfType(ComplianceServiceException.class, () -> client.screenRecipientAddress(other));

    // then
    assertThat(new Failure(thrown.httpStatus(), thrown.error().map(ApiError::code),
      thrown.error().map(ApiError::message), recordOf(exchangeId)))
      .usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseWhileDiditIsUnavailableAndScreenAgainOnRetry() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").asset(Asset.ETH)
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

  @Test
  void shouldRefuseAndRecordUnavailableWhenDiditIsTooSlow() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreeningDelayed(didit, WalletScreeningAnswer.screened(false, "LOW"),
      ComplianceServiceClientAutoConfiguration.READ_TIMEOUT);
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();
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
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();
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
