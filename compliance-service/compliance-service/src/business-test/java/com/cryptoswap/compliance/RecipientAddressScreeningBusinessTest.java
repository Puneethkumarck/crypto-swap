package com.cryptoswap.compliance;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.domain.screening.AddressScreening;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.test.TestCallerAdmission;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

class RecipientAddressScreeningBusinessTest extends BusinessTest {

  private static final String ETH_ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  private static final String BTC_ADDRESS = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq";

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

  private final ComplianceServiceClient client;
  private final ComplianceRecordRepository complianceRecord;

  @Autowired
  RecipientAddressScreeningBusinessTest(@LocalServerPort int port, ComplianceRecordRepository complianceRecord) {
    super(port);
    this.client = new ComplianceServiceClient(URI.create(serviceUrl),
      Map.of(TestCallerAdmission.HEADER, TestCallerAdmission.ADMITTED), Duration.ofSeconds(10));
    this.complianceRecord = complianceRecord;
  }

  @Test
  void shouldProceedWithAClearRecipientAddress() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(BTC_ADDRESS, "BTC");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "LOW"));
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.PROCEED)),
      List.of(new RecordedScreening(exchangeId, "BTC", BTC_ADDRESS, "CLEAR", "PROCEED")));

    // when
    var answer = client.screenRecipientAddress(new RecipientAddressScreeningRequest(exchangeId, Asset.BTC,
      BTC_ADDRESS));

    // then
    assertThat(new Outcome(List.of(answer), recordOf(exchangeId))).usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(1, didit);
  }

  @Test
  void shouldRefuseAFlaggedRecipientAddressAndAnswerARetryFromTheRecord() {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(true, "CRITICAL"));
    var request = new RecipientAddressScreeningRequest(exchangeId, Asset.USDT, ETH_ADDRESS);
    var refused = new ScreeningDecisionResponse(exchangeId, Decision.REFUSE);
    var expected = new Outcome(
      List.of(refused, refused),
      List.of(new RecordedScreening(exchangeId, "USDT", ETH_ADDRESS, "FLAGGED", "REFUSE")));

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
    var didit = new WalletScreeningRequest(ETH_ADDRESS, "ETH");
    var request = new RecipientAddressScreeningRequest(exchangeId, Asset.ETH, ETH_ADDRESS);
    diditStubs.stubWalletScreening(didit, 502);
    var first = client.screenRecipientAddress(request);
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "MEDIUM"));
    var expected = new Outcome(
      List.of(new ScreeningDecisionResponse(exchangeId, Decision.REFUSE),
        new ScreeningDecisionResponse(exchangeId, Decision.PROCEED)),
      List.of(new RecordedScreening(exchangeId, "ETH", ETH_ADDRESS, "UNAVAILABLE", "REFUSE"),
        new RecordedScreening(exchangeId, "ETH", ETH_ADDRESS, "CLEAR", "PROCEED")));

    // when
    var retried = client.screenRecipientAddress(request);

    // then
    assertThat(new Outcome(List.of(first, retried), recordOf(exchangeId))).usingRecursiveComparison()
      .isEqualTo(expected);
    diditStubs.verifyWalletScreeningCalls(2, didit);
  }

  private List<RecordedScreening> recordOf(UUID exchangeId) {
    return complianceRecord.findByExchangeId(exchangeId).stream().map(RecordedScreening::of).toList();
  }
}
