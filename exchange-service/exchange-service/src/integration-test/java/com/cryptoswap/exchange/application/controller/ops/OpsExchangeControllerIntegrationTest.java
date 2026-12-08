package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMovedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.NOT_JSON;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.ledgerApiError;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.postingsLackingAField;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.somePostingPage;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_PAGE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeCreatedAt;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecordResponse;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.postingResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.summaryResponseOf;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.twoOrdersConvertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.swept;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.uniqueSweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderingExchange;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingPage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.stubs.ledger.PostingsQuery;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class OpsExchangeControllerIntegrationTest extends RestControllerAbstractTest {

  private static final Instant FIRST = Instant.parse("2026-12-01T09:00:00.000001Z");
  private static final Instant SECOND = FIRST.plusSeconds(60);
  private static final String DEPOSIT_A = "bc1qdepositaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
  private static final String DEPOSIT_B = "bc1qdepositbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
  private static final String RECIPIENT_A = "0xAbCdEf0000000000000000000000000000000001";
  private static final String RECIPIENT_B = "0xAbCdEf0000000000000000000000000000000002";
  private static final String REFUND_A = "bc1qrefundaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
  private static final String REFUND_B = "bc1qrefundbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
  private static final String OTHER_SWEEP_HASH = "7c2e9a41d0b35f86e1a4c7d29b03e58f6a1d4c7e2b95f08a3d6e1c4b7a29f0e3";
  private static final String UNKNOWN_EXCHANGE_ID = "0f1e2d3c-4b5a-4968-8776-655443322110";

  private final ExchangeRepository exchanges;
  private final JdbcTemplate jdbcTemplate;

  private Exchange waiting;
  private Exchange confirming;

  @Autowired
  OpsExchangeControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, ExchangeRepository exchanges,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper, mockMvc);
    this.exchanges = exchanges;
    this.jdbcTemplate = jdbcTemplate;
  }

  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record SummaryPage(List<OpsExchangeSummaryResponse> content, PageMetadata page) {
  }

  private record PostingsPage(List<OpsPostingResponse> content, PageMetadata page) {
  }

  @BeforeEach
  void saveTwoExchanges() {
    jdbcTemplate.update("delete from exchange");
    jdbcTemplate.update("delete from exchange_operator_action");
    waiting = exchanges.save(exchangeCreatedAt(FIRST, DEPOSIT_A, RECIPIENT_A, REFUND_A));
    var created = exchanges.save(exchangeCreatedAt(SECOND, DEPOSIT_B, RECIPIENT_B, REFUND_B));
    confirming = exchanges.save(depositSeen(created, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast().exchange());
  }

  @Nested
  class SearchTests {

    @Test
    void shouldListEveryExchangeNewestFirst() throws Exception {
      // when
      var actual = search(searchRequest());

      // then
      assertThat(actual).isEqualTo(new SummaryPage(List.of(summaryResponseOf(confirming),
        summaryResponseOf(waiting)), new PageMetadata(20, 0, 2, 1)));
    }

    @Test
    void shouldFindAnExchangeByItsExchangeId() throws Exception {
      // when
      var actual = search(searchRequest().param("exchangeId", waiting.publicId().toString()));

      // then
      assertThat(actual).isEqualTo(new SummaryPage(List.of(summaryResponseOf(waiting)),
        new PageMetadata(20, 0, 1, 1)));
    }

    @Test
    void shouldFindTheExchangesOfAStatus() throws Exception {
      // when
      var actual = search(searchRequest().param("status", "CONFIRMING"));

      // then
      assertThat(actual.content()).containsExactly(summaryResponseOf(confirming));
    }

    @Test
    void shouldFindNothingForAStatusNoStageHasYet() throws Exception {
      // when
      var actual = search(searchRequest().param("status", "FINISHED"));

      // then
      assertThat(actual).isEqualTo(new SummaryPage(List.of(), new PageMetadata(20, 0, 0, 0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {DEPOSIT_A, RECIPIENT_A, REFUND_A})
    void shouldFindAnExchangeByAnyOfItsAddresses(String address) throws Exception {
      // when
      var actual = search(searchRequest().param("address", address));

      // then
      assertThat(actual.content()).containsExactly(summaryResponseOf(waiting));
    }

    @Test
    void shouldFindAnAddressWrittenInUpperCase() throws Exception {
      // when
      var actual = search(searchRequest().param("address", RECIPIENT_A.toUpperCase(Locale.ROOT)));

      // then
      assertThat(actual.content()).containsExactly(summaryResponseOf(waiting));
    }

    @Test
    void shouldNotFindPartOfAnAddress() throws Exception {
      // when
      var actual = search(searchRequest().param("address", DEPOSIT_A.substring(0, 10)));

      // then
      assertThat(actual.content()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldFindAnExchangeByItsTransactionHash(boolean upperCase) throws Exception {
      // given
      var hash = upperCase ? SOME_TRANSACTION_HASH.toUpperCase(Locale.ROOT) : SOME_TRANSACTION_HASH;

      // when
      var actual = search(searchRequest().param("transactionHash", hash));

      // then
      assertThat(actual.content()).containsExactly(summaryResponseOf(confirming));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldFindAnExchangeByAnyOfItsTransfersHashes(boolean upperCase) throws Exception {
      // given
      var swept = exchanges.save(swept(uniqueSweepingExchange(), new TransferResult(TransferOutcome.COMPLETED,
        OTHER_SWEEP_HASH, SOME_SWEEP_FEE)).getLast().exchange());
      var paidOut = exchanges.save(paidOut(uniquePayingOutExchange(), COMPLETED_PAYOUT).getLast().exchange());
      var refunded = exchanges.save(refunded(uniqueRefundingExchange(), COMPLETED_REFUND).getLast().exchange());
      var moved = exchanges.save(holdingMovedExchange());
      var expected = List.of(List.of(summaryResponseOf(swept)), List.of(summaryResponseOf(paidOut)),
        List.of(summaryResponseOf(refunded)), List.of(summaryResponseOf(moved)));
      var hashes = Stream.of(OTHER_SWEEP_HASH, SOME_PAYOUT_HASH, SOME_REFUND_HASH, SOME_HOLDING_MOVE_HASH)
        .map(hash -> upperCase ? hash.toUpperCase(Locale.ROOT) : hash).toList();

      // when
      var actual = searchEach(hashes);

      // then
      assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldNotFindATransferWithNoHashYet() throws Exception {
      // given
      exchanges.save(sweepingExchange());

      // when
      var actual = search(searchRequest().param("transactionHash", "null"));

      // then
      assertThat(actual.content()).isEmpty();
    }

    private List<List<OpsExchangeSummaryResponse>> searchEach(List<String> hashes) throws Exception {
      var found = new ArrayList<List<OpsExchangeSummaryResponse>>();
      for (var hash : hashes) {
        found.add(search(searchRequest().param("transactionHash", hash)).content());
      }
      return found;
    }

    @Test
    void shouldMatchEveryFilterGiven() throws Exception {
      // when
      var actual = search(searchRequest().param("address", RECIPIENT_A).param("status", "EXPIRED"));

      // then
      assertThat(actual.content()).isEmpty();
    }

    @Test
    void shouldReadOnePageAtATime() throws Exception {
      // when
      var actual = search(searchRequest().param("size", "1").param("page", "1"));

      // then
      assertThat(actual).isEqualTo(new SummaryPage(List.of(summaryResponseOf(waiting)),
        new PageMetadata(1, 1, 2, 2)));
    }

    @ParameterizedTest
    @CsvSource({"exchangeId, not-a-uuid", "status, NOPE", "address, ''", "address, ' '", "address, '\u2003'",
      "transactionHash, '\u001c'", "transactionHash, ''",
      "size, 0", "size, 101", "page, -1", "page, 21474837",
      "address, aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
      "transactionHash, aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void shouldRefuseAnInvalidSearch(String name, String value) throws Exception {
      // when
      var result = mockMvc.perform(searchRequest().param(name, value)).andReturn();

      // then
      assertInvalid(result);
    }

    @Test
    void shouldCarryNoActionSecretHash() throws Exception {
      // when
      var body = mockMvc.perform(searchRequest()).andReturn().getResponse().getContentAsString();

      // then
      assertThat(body).doesNotContain(waiting.actionSecretHash().value()).doesNotContainIgnoringCase("secret");
    }

    private MockHttpServletRequestBuilder searchRequest() {
      return operator(get(OpsRoutes.EXCHANGES));
    }

    private SummaryPage search(MockHttpServletRequestBuilder request) throws Exception {
      return read(request, SummaryPage.class);
    }
  }

  @Nested
  class ViewTests {

    @Test
    void shouldShowAnExchangeWithItsDepositAndStageHistory() throws Exception {
      // given
      var confirmed = depositSeen(confirming, seenDeposit(2), REQUIRED_CONFIRMATIONS).getLast().exchange();
      var postingRequested = exchanges.save(confirmed.requestPosting(SOME_DEPOSIT_CLOCK).exchange());

      // when
      var actual = read(view(postingRequested.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(postingRequested));
    }

    @Test
    void shouldShowAnExchangeWithNoDeposit() throws Exception {
      // when
      var actual = read(view(waiting.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(waiting));
    }

    @Test
    void shouldShowTheVenueOrdersOfAConvertedExchange() throws Exception {
      // given
      var converted = exchanges.save(twoOrdersConvertedExchange());

      // when
      var actual = read(view(converted.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(converted));
    }

    @Test
    void shouldShowAVenueOrderInFlight() throws Exception {
      // given
      var ordering = exchanges.save(firstOrderingExchange());

      // when
      var actual = read(view(ordering.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(ordering));
    }

    @Test
    void shouldShowAFailedVenueOrderWithItsReason() throws Exception {
      // given
      var failed = exchanges.save(firstOrderSettledExchange(FAILED_ORDER));

      // when
      var actual = read(view(failed.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(failed));
    }

    @Test
    void shouldShowTheSweepAndPayoutOfAPaidOutExchange() throws Exception {
      // given
      var paidOut = exchanges.save(paidOutExchange());

      // when
      var actual = read(view(paidOut.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(paidOut));
    }

    @Test
    void shouldShowASweepInFlight() throws Exception {
      // given
      var sweeping = exchanges.save(sweepingExchange());

      // when
      var actual = read(view(sweeping.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(sweeping));
    }

    @Test
    void shouldShowAFailedPayoutWithItsReason() throws Exception {
      // given
      var refused = exchanges.save(payoutRefusedExchange());

      // when
      var actual = read(view(refused.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(refused));
    }

    @Test
    void shouldShowARefundToTheRefundAddress() throws Exception {
      // given
      var refunded = exchanges.save(refundedExchange());

      // when
      var actual = read(view(refunded.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(refunded));
    }

    @Test
    void shouldShowTheMoveToTheHoldingWalletAndTheRefundFromIt() throws Exception {
      // given
      var refunding = exchanges.save(holdingRefundingExchange());

      // when
      var actual = read(view(refunding.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(exchangeResponseOf(refunding));
    }

    @Test
    void shouldShowNoVenueOrderOrTransferOfAWaitingExchange() throws Exception {
      // when
      var actual = read(view(waiting.publicId().toString()), OpsExchangeResponse.class);

      // then
      assertThat(List.of(actual.venueOrders(), actual.transfers())).containsExactly(List.of(), List.of());
    }

    @Test
    void shouldCarryNoActionSecretHash() throws Exception {
      // when
      var body = mockMvc.perform(view(waiting.publicId().toString())).andReturn().getResponse()
        .getContentAsString();

      // then
      assertThat(body).doesNotContain(waiting.actionSecretHash().value()).doesNotContainIgnoringCase("secret");
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
      // when
      var result = mockMvc.perform(view(UNKNOWN_EXCHANGE_ID)).andReturn();

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID " + UNKNOWN_EXCHANGE_ID);
    }

    @Test
    void shouldRefuseAPathThatIsNotAnExchangeId() throws Exception {
      // when
      var result = mockMvc.perform(view("not-a-uuid")).andReturn();

      // then
      assertInvalid(result);
    }

    private MockHttpServletRequestBuilder view(String exchangeId) {
      return operator(get(OpsRoutes.EXCHANGE, exchangeId));
    }
  }

  @Nested
  class PostingsTests {

    @Test
    void shouldShowThePostingsLedgerServiceHolds() throws Exception {
      // given
      ledgerService.stubPostings(new PostingsQuery(waiting.publicId(), 0, 20), somePostingPage(waiting.publicId()));

      // when
      var actual = read(postings(waiting.publicId().toString()), PostingsPage.class);

      // then
      assertThat(actual).isEqualTo(new PostingsPage(SOME_POSTING_PAGE.items().stream()
        .map(posting -> postingResponseOf(posting)).toList(), new PageMetadata(20, 0, 2, 1)));
    }

    @Test
    void shouldPassThePageOnToLedgerService() throws Exception {
      // given
      ledgerService.stubPostings(new PostingsQuery(waiting.publicId(), 1, 5), postingPage(List.of(), 1, 5, 7));

      // when
      var actual = read(postings(waiting.publicId().toString()).param("page", "1").param("size", "5"),
        PostingsPage.class);

      // then
      assertThat(actual).isEqualTo(new PostingsPage(List.of(), new PageMetadata(5, 1, 7, 2)));
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
      // when
      var result = mockMvc.perform(postings(UNKNOWN_EXCHANGE_ID)).andReturn();

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID " + UNKNOWN_EXCHANGE_ID);
    }

    @Test
    void shouldNotAskLedgerServiceAboutAnUnknownExchange() throws Exception {
      // when
      mockMvc.perform(postings(UNKNOWN_EXCHANGE_ID)).andReturn();

      // then
      assertThat(ledgerService.postingReads(new PostingsQuery(UUID.fromString(UNKNOWN_EXCHANGE_ID), 0, 20)))
        .isZero();
    }

    @Test
    void shouldAnswerUnavailableWhenLedgerServiceIsDown() throws Exception {
      // given
      ledgerService.stubPostingsFault(new PostingsQuery(waiting.publicId(), 0, 20), Fault.CONNECTION_RESET_BY_PEER);

      // when
      var result = mockMvc.perform(postings(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
    }

    @Test
    void shouldAnswerUnavailableWhenLedgerServiceAnswersAPostingLackingAField() throws Exception {
      // given
      ledgerService.stubPostingsBody(new PostingsQuery(waiting.publicId(), 0, 20), 200,
        postingsLackingAField(waiting.publicId()));

      // when
      var result = mockMvc.perform(postings(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
    }

    @Test
    void shouldAnswerAnInternalErrorWhenLedgerServiceRefuses() throws Exception {
      // given
      ledgerService.stubPostingsError(new PostingsQuery(waiting.publicId(), 0, 20), 400,
        ledgerApiError("CSW-LED-0001", "Bad Request"));

      // when
      var result = mockMvc.perform(postings(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
    }

    @ParameterizedTest
    @CsvSource({"size, 101", "size, 0", "page, -1", "page, 21474837"})
    void shouldRefuseAPageOutOfBounds(String name, String value) throws Exception {
      // when
      var result = mockMvc.perform(postings(waiting.publicId().toString()).param(name, value)).andReturn();

      // then
      assertInvalid(result);
    }

    private MockHttpServletRequestBuilder postings(String exchangeId) {
      return operator(get(OpsRoutes.EXCHANGE_POSTINGS, exchangeId));
    }
  }

  @Nested
  class ComplianceRecordTests {

    @Test
    void shouldShowTheRecordComplianceServiceHolds() throws Exception {
      // given
      complianceService.stubComplianceRecord(waiting.publicId(),
        ComplianceRecordFixtures.fullComplianceRecord(waiting.publicId()));

      // when
      var actual = read(record(waiting.publicId().toString()), OpsComplianceRecordResponse.class);

      // then
      assertThat(actual).isEqualTo(fullComplianceRecordResponse(waiting.publicId()));
    }

    @Test
    void shouldShowAnEmptyRecord() throws Exception {
      // given
      complianceService.stubComplianceRecord(waiting.publicId(),
        ComplianceRecordFixtures.emptyComplianceRecord(waiting.publicId()));

      // when
      var actual = read(record(waiting.publicId().toString()), OpsComplianceRecordResponse.class);

      // then
      assertThat(actual).isEqualTo(new OpsComplianceRecordResponse(waiting.publicId(), List.of(), List.of(),
        List.of(), List.of()));
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
      // when
      var result = mockMvc.perform(record(UNKNOWN_EXCHANGE_ID)).andReturn();

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID " + UNKNOWN_EXCHANGE_ID);
    }

    @Test
    void shouldNotAskComplianceServiceAboutAnUnknownExchange() throws Exception {
      // when
      mockMvc.perform(record(UNKNOWN_EXCHANGE_ID)).andReturn();

      // then
      assertThat(complianceService.complianceRecordReads(UUID.fromString(UNKNOWN_EXCHANGE_ID))).isZero();
    }

    @Test
    void shouldAnswerUnavailableWhenComplianceServiceFails() throws Exception {
      // given
      complianceService.stubComplianceRecordError(waiting.publicId(), 500,
        complianceApiError("CSW-CMP-0500", "Internal Server Error"));

      // when
      var result = mockMvc.perform(record(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
    }

    @Test
    void shouldAnswerUnavailableWhenComplianceServiceAnswersABodyThatIsNotJson() throws Exception {
      // given
      complianceService.stubComplianceRecordBody(waiting.publicId(), 200, NOT_JSON);

      // when
      var result = mockMvc.perform(record(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
    }

    @Test
    void shouldAnswerAnInternalErrorWhenTheRecordIsOfAnotherExchange() throws Exception {
      // given
      complianceService.stubComplianceRecord(waiting.publicId(),
        ComplianceRecordFixtures.emptyComplianceRecord(SOME_EXCHANGE_ID));

      // when
      var result = mockMvc.perform(record(waiting.publicId().toString())).andReturn();

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
    }

    private MockHttpServletRequestBuilder record(String exchangeId) {
      return operator(get(OpsRoutes.EXCHANGE_COMPLIANCE_RECORD, exchangeId));
    }
  }

  @Nested
  class AccessTests {

    @ParameterizedTest
    @ValueSource(strings = {OpsRoutes.EXCHANGES, OpsRoutes.EXCHANGE, OpsRoutes.EXCHANGE_POSTINGS,
      OpsRoutes.EXCHANGE_COMPLIANCE_RECORD})
    void shouldRefuseAReadWithoutAKey(String route) throws Exception {
      // when
      var result = mockMvc.perform(get(route, waiting.publicId())).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
    }

    @Test
    void shouldRecordNoOperatorActionForReads() throws Exception {
      // given
      var exchangeId = waiting.publicId();
      ledgerService.stubPostings(new PostingsQuery(exchangeId, 0, 20), somePostingPage(exchangeId));
      complianceService.stubComplianceRecord(exchangeId, ComplianceRecordFixtures.emptyComplianceRecord(exchangeId));
      mockMvc.perform(operator(get(OpsRoutes.EXCHANGES).param("exchangeId", exchangeId.toString())));
      mockMvc.perform(operator(get(OpsRoutes.EXCHANGE, exchangeId)));
      mockMvc.perform(operator(get(OpsRoutes.EXCHANGE_POSTINGS, exchangeId)));

      // when
      mockMvc.perform(operator(get(OpsRoutes.EXCHANGE_COMPLIANCE_RECORD, exchangeId)));

      // then
      assertThat(jdbcTemplate.queryForObject("select count(*) from exchange_operator_action", Integer.class))
        .isZero();
    }
  }

  private static MockHttpServletRequestBuilder operator(MockHttpServletRequestBuilder request) {
    return request.header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY));
  }

  private <T> T read(MockHttpServletRequestBuilder request, Class<T> type) throws Exception {
    var result = mockMvc.perform(request).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), type);
  }

  private void assertInvalid(MvcResult result) throws Exception {
    var body = objectMapper.readValue(result.getResponse().getContentAsString(), JsonNode.class);
    assertThat(Map.of("status", result.getResponse().getStatus(), "code", body.get("code").asString()))
      .isEqualTo(Map.of("status", 400, "code", ErrorCodes.INVALID_REQUEST));
  }
}
