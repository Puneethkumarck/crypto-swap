package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.approvalRequestBuilder;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.uniqueAwaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.uniqueFinishedExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.ActionLinkOutcome;
import com.cryptoswap.exchange.api.model.ActionLinkReissueResponse;
import com.cryptoswap.exchange.api.model.ApprovalDecision;
import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.notice.NoticeComposer;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.fixtures.InvalidReissueActionLinkRequestProvider;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkAnswer;
import com.cryptoswap.exchange.test.stubs.postmark.PostmarkEmail;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// The action-link-reissue spec (#43), called as an operator with a key of the test profile (ADR-0025), with Postmark
// stubbed: it takes any email unless a test stubs an answer for its Exchange. Each test writes Exchanges of its own.
class ActionLinkReissueControllerIntegrationTest extends RestControllerAbstractTest {

  private static final Pattern SECRET = Pattern.compile("#secret=([A-Za-z0-9_-]{43})");

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  // What is on file of a reissue.
  private record Reissued(String email, String reason, @Nullable String outcome) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;
  private final ActionTokenRepository tokens;
  private final NoticeComposer composer;

  @Autowired
  ActionLinkReissueControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    ExchangeRepository exchanges, ActionTokenRepository tokens, NoticeComposer composer) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.exchanges = exchanges;
    this.tokens = tokens;
    this.composer = composer;
  }

  // Before and after, so no action is left for another class that shares the context.
  @BeforeEach
  @AfterEach
  void clearActions() {
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Nested
  class WhenReissuing {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldEmailANewLinkForARefundAddressAndRecordTheAction(CapturedOutput output) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = reissue(pending.publicId(), "op-link-1");

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ActionLinkReissueResponse.class))
        .isEqualTo(new ActionLinkReissueResponse(pending.publicId(), ActionLinkOutcome.SENT));
      var token = onlyTokenEmailedAbout(pending);
      assertThat(postmark.sentAbout(pending.publicId())).containsExactly(PostmarkEmail.of(SOME_REISSUE_EMAIL,
        "A new link to give a Refund Address",
        composer.composeReissue(pending, SOME_REISSUE_EMAIL, new ActionToken(token)).text()));
      assertThat(purposesOfTokens(pending)).containsExactly("OPERATOR_REISSUE");
      assertThat(tokens.hashesIssuedAfter(pending.id(), Instant.EPOCH)).containsExactly(ActionSecretHash.of(token));
      assertThat(reissuesOf(pending)).containsExactly(new Reissued(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON, "SENT"));
      assertThat(exchanges.findByPublicId(pending.publicId()).orElseThrow().email()).isEqualTo(SOME_EMAIL);
      assertThat(actionsOn(pending)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.REISSUE_ACTION_LINK, SubjectType.EXCHANGE,
          pending.publicId().toString(), SOME_REISSUE_REASON, Instant.EPOCH));
      assertThat(result.getResponse().getContentAsString()).doesNotContain(token).doesNotContain(SOME_REISSUE_EMAIL);
      assertThat(output.getAll()).doesNotContain(token).doesNotContain(SOME_REISSUE_EMAIL);
    }

    @Test
    void shouldEmailANewLinkToAnswerWhileTheApprovalIsOpen() throws Exception {
      // given
      var awaiting = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));

      // when
      var result = reissue(awaiting.publicId(), "op-link-approval");

      // then
      assertThat(responseReader.read(result, ActionLinkReissueResponse.class))
        .isEqualTo(new ActionLinkReissueResponse(awaiting.publicId(), ActionLinkOutcome.SENT));
      var token = onlyTokenEmailedAbout(awaiting);
      assertThat(postmark.sentAbout(awaiting.publicId())).containsExactly(PostmarkEmail.of(SOME_REISSUE_EMAIL,
        "A new link to answer for your Exchange",
        composer.composeReissue(awaiting, SOME_REISSUE_EMAIL, new ActionToken(token)).text()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("com.cryptoswap.exchange.application.controller.ops.ActionLinkReissueControllerIntegrationTest#waitingForNothing")
    void shouldRefuseAnExchangeThatWaitsForNoAnswer(String name, Exchange exchange) throws Exception {
      // given
      var saved = exchanges.save(exchange);

      // when
      var result = reissue(saved.publicId(), "op-link-refused");

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.ACTION_LINK_NOT_WANTED,
        "Exchange %s waits for no answer from the Guest".formatted(saved.publicId()));
      assertNothingDone(saved);
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = reissue(unknown, "op-link-unknown");

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID %s".formatted(unknown));
    }

    @Test
    void shouldAnswerUndeliverableWhenPostmarkRefusesTheRecipient() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      postmark.stubSendErrorMentioning(pending.publicId().toString(), 422,
        PostmarkAnswer.refused(406, "You tried to send to recipient(s) that have been marked as inactive."));

      // when
      var result = reissue(pending.publicId(), "op-link-inactive");

      // then
      assertThat(responseReader.read(result, ActionLinkReissueResponse.class))
        .isEqualTo(new ActionLinkReissueResponse(pending.publicId(), ActionLinkOutcome.UNDELIVERABLE));
      assertThat(reissuesOf(pending))
        .containsExactly(new Reissued(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON, "UNDELIVERABLE"));
    }

    @Test
    void shouldAnswerAnInternalErrorWhenPostmarkRefusesOurConfiguration() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      postmark.stubSendErrorMentioning(pending.publicId().toString(), 401,
        PostmarkAnswer.refused(10, "Bad or missing API token"));

      // when
      var result = reissue(pending.publicId(), "op-link-ours");

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertThat(reissuesOf(pending)).containsExactly(new Reissued(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON, null));
    }
  }

  @Nested
  class WhenTheRequestIsInvalid {

    @ParameterizedTest
    @ArgumentsSource(InvalidReissueActionLinkRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndDoNothing(ReissueActionLinkRequest request, Map<String, List<String>> errors)
      throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, "op-link-invalid", objectMapper.writeValueAsString(
        request));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertNothingDone(pending);
    }

    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, "op-link-unicode",
        "{\"email\":\"" + SOME_REISSUE_EMAIL + "\",\"reason\":\"Checked \\ud800\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertNothingDone(pending);
    }

    @ParameterizedTest
    @CsvSource({"ab", "a23456789012345678901234567890123456z", "'op key'", "op-é1"})
    void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, key, body(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
      assertNothingDone(pending);
    }

    @Test
    void shouldRefuseARequestWithoutAKey() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, null, body(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertNothingDone(pending);
    }

    @Test
    void shouldRefuseAPathIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/exchanges/not-a-uuid/action-link")
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-path")
        .contentType(MediaType.APPLICATION_JSON).content(body(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Parameter exchangeId has an invalid value");
    }

    @Test
    void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = mockMvc.perform(post(OpsRoutes.EXCHANGE_ACTION_LINK, pending.publicId())
        .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-no-operator").contentType(MediaType.APPLICATION_JSON)
        .content(body(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
      assertNothingDone(pending);
    }
  }

  @Nested
  class WhenSentAgain {

    @Test
    void shouldAnswerTheOutcomeAndSendNothingOnceSent() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      var first = reissue(pending.publicId(), "op-link-replay");

      // when
      var second = reissue(pending.publicId(), "op-link-replay");

      // then
      assertThat(responseReader.read(second, ActionLinkReissueResponse.class))
        .isEqualTo(responseReader.read(first, ActionLinkReissueResponse.class));
      assertThat(postmark.sentAbout(pending.publicId())).hasSize(1);
      assertThat(tokens.hashesIssuedAfter(pending.id(), Instant.EPOCH)).hasSize(1);
      assertThat(actionsOn(pending)).hasSize(1);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void shouldSendAgainWithANewTokenAfterPostmarkWasUnavailable(CapturedOutput output) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      postmark.stubUnavailableOnceMentioning(pending.publicId().toString(), "m-after-503");
      var first = reissue(pending.publicId(), "op-link-retry");

      // when
      var second = reissue(pending.publicId(), "op-link-retry");

      // then
      assertApiError(first, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.EMAIL_UNAVAILABLE,
        HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
      assertThat(responseReader.read(second, ActionLinkReissueResponse.class))
        .isEqualTo(new ActionLinkReissueResponse(pending.publicId(), ActionLinkOutcome.SENT));
      assertThat(tokens.hashesIssuedAfter(pending.id(), Instant.EPOCH)).hasSize(2);
      assertThat(actionsOn(pending)).hasSize(1);
      assertThat(reissuesOf(pending)).containsExactly(new Reissued(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON, "SENT"));
      assertThat(first.getResponse().getContentAsString()).doesNotContain(SOME_REISSUE_EMAIL);
      assertThat(output.getAll()).doesNotContain(SOME_REISSUE_EMAIL);
    }

    @ParameterizedTest
    @CsvSource({"other@example.com, Deposit checked with the Guest", "guest.new@example.com, Another reason"})
    void shouldRefuseAKeyReusedWithAnotherAddressOrReason(String email, String reason) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      reissue(pending.publicId(), "op-link-reused");

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, "op-link-reused", body(email, reason));

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-link-reused was already used to send a link elsewhere or for another reason");
      assertThat(postmark.sentAbout(pending.publicId())).hasSize(1);
    }
  }

  @Nested
  class WhenTheGuestActs {

    @ParameterizedTest
    @EnumSource(ApprovalDecision.class)
    void shouldTakeTheAnswerGivenWithTheReissuedToken(ApprovalDecision decision) throws Exception {
      // given
      var awaiting = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
      reissue(awaiting.publicId(), "op-link-answer");
      var token = onlyTokenEmailedAbout(awaiting);

      // when
      var result = answer(awaiting, approvalRequestBuilder().answer(decision).actionSecret(token).build());

      // then
      assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString())
        .isEqualTo(HttpStatus.OK.value());
    }

    // A reissue revokes nothing: the action secret the Guest's browser made still works (ADR-0009).
    @Test
    void shouldStillTakeTheActionSecretAfterAReissue() throws Exception {
      // given
      var awaiting = exchanges.save(uniqueAwaitingApprovalExchange(Clock.systemUTC()));
      reissue(awaiting.publicId(), "op-link-secret");

      // when
      var result = answer(awaiting, approvalRequestBuilder().answer(ApprovalDecision.APPROVE).build());

      // then
      assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString())
        .isEqualTo(HttpStatus.OK.value());
    }

    private MvcResult answer(Exchange exchange, ApprovalRequest request) throws Exception {
      return mockMvc.perform(post(GuestRoutes.APPROVAL, exchange.publicId()).contentType(MediaType.APPLICATION_JSON)
        .header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
        .content(objectMapper.writeValueAsString(request))).andReturn();
    }
  }

  @Nested
  class WhenTheActionCannotBeRecorded {

    // The one reason the audit trail refuses while the constraint is in place.
    private static final String REFUSED_REASON = "The audit trail refuses this reason";

    @BeforeEach
    void refuseOneReason() {
      jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_reissue_reason "
        + "check (reason <> '" + REFUSED_REASON + "')");
    }

    @AfterEach
    void acceptEveryReason() {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_reissue_reason");
    }

    @Test
    void shouldKeepNoOrderAndSendNothing() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postReissue(pending.publicId(), ALICE_KEY, "op-link-refused",
        body(SOME_REISSUE_EMAIL, REFUSED_REASON));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertNothingDone(pending);
    }
  }

  static Stream<Arguments> waitingForNothing() {
    var given = uniqueRefundAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS,
      new IdempotencyKey(UUID.randomUUID())).exchange();
    return Stream.of(Arguments.of("Waiting", uniqueExchangeCreatedFrom(uniqueIpKey())),
      Arguments.of("Finished", uniqueFinishedExchange()),
      Arguments.of("Refund Pending with a Refund Address", given));
  }

  private MvcResult reissue(UUID exchangeId, String key) throws Exception {
    return postReissue(exchangeId, ALICE_KEY, key, body(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON));
  }

  private String body(String email, String reason) {
    return objectMapper.writeValueAsString(new ReissueActionLinkRequest(email, reason));
  }

  private MvcResult postReissue(UUID exchangeId, String operatorKey, @Nullable String key, String body)
    throws Exception {
    var request = post(OpsRoutes.EXCHANGE_ACTION_LINK, exchangeId)
      .header(HttpHeaders.AUTHORIZATION, bearer(operatorKey))
      .contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key);
    }
    return mockMvc.perform(request).andReturn();
  }

  // The token in the link of the one email sent about the Exchange.
  private String onlyTokenEmailedAbout(Exchange exchange) {
    var sent = postmark.sentAbout(exchange.publicId());
    assertThat(sent).hasSize(1);
    var matcher = SECRET.matcher(sent.getFirst().textBody());
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private List<String> purposesOfTokens(Exchange exchange) {
    return jdbcTemplate.queryForList("select purpose from exchange_action_token where exchange_id = ?", String.class,
      exchange.id().toString());
  }

  private List<Reissued> reissuesOf(Exchange exchange) {
    return jdbcTemplate.query("select email, reason, outcome from exchange_action_link_reissue where exchange_id = ?",
      (row, number) -> new Reissued(row.getString("email"), row.getString("reason"), row.getString("outcome")),
      exchange.id().toString());
  }

  private List<OperatorActionResponse> actionsOn(Exchange exchange) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.EXCHANGE.name())
      .param("subject", exchange.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  // No order, no token, no email and no operator action for the Exchange.
  private void assertNothingDone(Exchange exchange) throws Exception {
    assertThat(reissuesOf(exchange)).isEmpty();
    assertThat(tokens.hashesIssuedAfter(exchange.id(), Instant.EPOCH)).isEmpty();
    assertThat(postmark.sentAbout(exchange.publicId())).isEmpty();
    assertThat(actionsOn(exchange)).isEmpty();
  }
}
