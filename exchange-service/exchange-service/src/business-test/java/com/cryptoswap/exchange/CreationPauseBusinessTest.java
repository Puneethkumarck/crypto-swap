package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.api.model.OpsFixtures.SOME_PAUSE_REASON;
import static com.cryptoswap.exchange.api.model.OpsFixtures.SOME_RESUME_REASON;
import static com.cryptoswap.exchange.api.model.OpsFixtures.pauseRequestBuilder;
import static com.cryptoswap.exchange.api.model.OpsFixtures.resumeRequestBuilder;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_RECIPIENT;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_REFUND;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.valid;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

// An operator pauses and resumes the creation of new Exchanges over the Ops Console routes with the test
// profile's keys, as the Ops Console would, while a Guest creates and reads Exchanges through
// exchange-service-client (#35). exchange-service-client has no ops methods, so the ops routes are called
// with the JDK's HTTP client.
class CreationPauseBusinessTest extends BusinessTest {

  private static final String PAUSED_MESSAGE = "Creation of new Exchanges is paused for BTC to ETH; try again later";

  private final ObjectMapper objectMapper;
  private final JdbcTemplate jdbcTemplate;
  private final HttpClient http = HttpClient.newHttpClient();
  private String key;

  // What a refused call carries.
  private record Refusal(int httpStatus, Optional<ApiError> error) {

    static Refusal of(ExchangeServiceException exception) {
      return new Refusal(exception.httpStatus(), exception.error());
    }
  }

  // What a page of operator actions says of itself, apart from its entries.
  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record ActionsPage(List<OperatorActionResponse> content, PageMetadata page) {
  }

  @Autowired
  CreationPauseBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, JdbcTemplate jdbcTemplate) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.jdbcTemplate = jdbcTemplate;
  }

  // Every test starts with nothing paused and nothing recorded.
  @BeforeEach
  void clearPausesAndActions() {
    jdbcTemplate.update("delete from exchange_creation_pause");
    jdbcTemplate.update("delete from exchange_operator_action");
    key = UUID.randomUUID().toString();
  }

  @Test
  void shouldRefuseCreationOfAPausedPairBeforeAskingAnyService() throws Exception {
    // given
    givenEveryCheckPasses();
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.CREATION_PAUSED, PAUSED_MESSAGE))));
    assertThat(venueService.quoteQueries()).isZero();
    assertThat(complianceService.screenings()).isZero();
    assertThat(custodyService.assignedExchangeIds()).isEmpty();
  }

  @Test
  void shouldCreateAnExchangeOfAnotherPairWhileOneIsPaused() throws Exception {
    // given
    givenEveryCheckPasses();
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, pauseRequestBuilder().send(Asset.ETH).receive(Asset.BTC).build());

    // when
    var actual = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(exchangeResponse(actual.exchangeId(), actual.depositDeadline()));
  }

  @Test
  void shouldReadAnExchangeCreatedBeforeThePause() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

    // when
    var actual = exchangeServiceClient.exchange(created.exchangeId());

    // then
    assertThat(actual).isEqualTo(exchangeResponse(created.exchangeId(), created.depositDeadline()));
  }

  @Test
  void shouldReplayACreationMadeBeforeThePause() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

    // when
    var actual = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(created);
  }

  @Test
  void shouldCreateTheRefusedExchangeOnceThePairIsResumed() throws Exception {
    // given
    givenEveryCheckPasses();
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
    var refused = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));
    change(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());

    // when
    var actual = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(Refusal.of(refused)).isEqualTo(new Refusal(409, Optional.of(apiError(HttpStatus.CONFLICT,
      ErrorCodes.CREATION_PAUSED, PAUSED_MESSAGE))));
    assertThat(actual).isEqualTo(exchangeResponse(actual.exchangeId(), actual.depositDeadline()));
    assertThat(custodyService.assignedExchangeIds()).containsExactly(actual.exchangeId());
  }

  @Test
  void shouldReadBackWhoPausedAndResumedThePair() throws Exception {
    // given
    var before = Instant.now();
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
    change(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());

    // when
    var actual = actions("CREATION", "BTC-ETH");

    // then
    var expected = new ActionsPage(List.of(
      new OperatorActionResponse(UUID.randomUUID(), BOB, OperatorActionType.RESUME_CREATION, SubjectType.CREATION,
        "BTC-ETH", SOME_RESUME_REASON, before),
      new OperatorActionResponse(UUID.randomUUID(), ALICE, OperatorActionType.PAUSE_CREATION, SubjectType.CREATION,
        "BTC-ETH", SOME_PAUSE_REASON, before)),
      new PageMetadata(20, 0, 2, 1));
    assertThat(actual).usingRecursiveComparison().ignoringFields("content.id", "content.actedAt").isEqualTo(expected);
    assertThat(actual.content()).allSatisfy(action -> assertThat(action.actedAt()).isBetween(before, Instant.now()));
  }

  private void givenEveryCheckPasses() {
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
  }

  private void change(String route, String operatorKey, CreationPauseRequest request)
    throws IOException, InterruptedException {
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + route))
      .header(HttpHeaders.AUTHORIZATION, bearer(operatorKey))
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(request)))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(204);
  }

  private ActionsPage actions(String subjectType, String subject) throws IOException, InterruptedException {
    var uri = URI.create("%s%s?subjectType=%s&subject=%s".formatted(serviceUrl, OpsRoutes.OPERATOR_ACTIONS,
      subjectType, subject));
    var response = http.send(HttpRequest.newBuilder(uri)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET()
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), ActionsPage.class);
  }
}
