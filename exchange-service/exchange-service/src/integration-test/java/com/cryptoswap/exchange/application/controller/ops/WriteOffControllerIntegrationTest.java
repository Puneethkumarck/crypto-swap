package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.REJECT_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_ORIGIN;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.approvedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.firstReference;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.postedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.recordWriteOffBuilder;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedAgainWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.refusedWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.retriedReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.EntrySide;
import com.cryptoswap.exchange.api.model.LedgerAccount;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsPostingEntryResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.api.model.WriteOffOrderRequest;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import com.cryptoswap.exchange.api.model.WriteOffStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.writeoff.WriteOffRepository;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.exchange.test.fixtures.InvalidWriteOffOrderRequestProvider;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class WriteOffControllerIntegrationTest extends RestControllerAbstractTest {

  private static final Duration RELAYED_WITHIN = Duration.ofSeconds(20);
  private static final Duration NOTHING_WITHIN = Duration.ofSeconds(3);
  private static final com.cryptoswap.ledger.api.model.Asset LEDGER_BTC = com.cryptoswap.ledger.api.model.Asset.BTC;

  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record ReadPage(List<WriteOffResponse> content, PageMetadata page) {
  }

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final WriteOffRepository writeOffs;
  private final String kafkaBrokers;
  private final String postingTopic;
  private final String resultTopic;

  @Autowired
  WriteOffControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    WriteOffRepository writeOffs, Environment environment, EventRouting routing) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.writeOffs = writeOffs;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.postingTopic = routing.outputFor(PostingRequestedEvent.class).destination();
    this.resultTopic = Objects.requireNonNull(routing.inbound().get("posting-result"));
  }

  @BeforeEach
  @AfterEach
  void clearWriteOffsAndActions() {
    jdbcTemplate.update("delete from exchange_write_off");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Nested
  class WhenListing {

    @Test
    void shouldListPendingAndPostedWriteOffsNewestFirst() throws Exception {
      // given
      var posted = writeOffs.save(postedWriteOff());
      var pending = writeOffs.save(WriteOff.createNew(recordWriteOffBuilder().origin("later").build(),
        Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(1))).writeOff());

      // when
      var page = list("?page=0&size=20");

      // then
      assertThat(page.content()).extracting(WriteOffResponse::id, WriteOffResponse::status).containsExactly(
        tuple(pending.publicId(), WriteOffStatus.PENDING),
        tuple(posted.publicId(), WriteOffStatus.POSTING_COMPLETED));
      assertThat(page.page()).isEqualTo(new PageMetadata(20, 0, 2, 1));
      assertThat(page.content().getLast()).isEqualTo(new WriteOffResponse(posted.publicId(), SOME_EXCHANGE_ID, null,
        btc("0.01"), WRITE_OFF_REASON, WRITE_OFF_ORIGIN, entries(), WriteOffStatus.POSTING_COMPLETED,
        firstReference(posted), SOME_DEPOSIT_CLOCK.instant(),
        posted.statusHistory().getLast().changedAt().toInstant()));
    }

    @Test
    void shouldAnswerAPage() throws Exception {
      // given
      var oldest = writeOffs.save(pendingWriteOff());
      writeOffs.save(WriteOff.createNew(recordWriteOffBuilder().origin("second").build(),
        Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(1))).writeOff());
      writeOffs.save(WriteOff.createNew(recordWriteOffBuilder().origin("third").build(),
        Clock.offset(SOME_DEPOSIT_CLOCK, Duration.ofMinutes(2))).writeOff());

      // when
      var page = list("?size=2&page=1");

      // then
      assertThat(page.content()).extracting(WriteOffResponse::id).containsExactly(oldest.publicId());
      assertThat(page.page()).isEqualTo(new PageMetadata(2, 1, 3, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"size=0", "size=101", "page=-1", "page=21474837"})
    void shouldRefuseAPageOutOfBounds(String query) throws Exception {
      // when
      var result = mockMvc.perform(get(OpsRoutes.WRITE_OFFS + "?" + query)
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST);
    }

    @Test
    void shouldRefuseTheListWithoutAKey() throws Exception {
      // when
      var result = mockMvc.perform(get(OpsRoutes.WRITE_OFFS)).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
    }
  }

  @Nested
  class WhenApproving {

    @Test
    void shouldPostTheWriteOffToLossesAndRecordTheApproval() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-1",
        body(APPROVE_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, WriteOffResponse.class).status())
        .isEqualTo(WriteOffStatus.POSTING_TRIGGERED);
      assertThat(postingRequests(pending, 1)).singleElement().usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(new PostingRequestedEvent(SOME_EXCHANGE_ID, null, firstReference(pending), WRITE_OFF_REASON,
          List.of(debit(Account.LOSSES, LEDGER_BTC, "0.01"), credit(Account.CUSTODY, LEDGER_BTC, "0.01"))));
      assertThat(actionsOn(pending)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.APPROVE_WRITE_OFF,
          SubjectType.WRITE_OFF, pending.publicId().toString(), APPROVE_REASON, Instant.EPOCH));
    }

    @Test
    void shouldPostAWriteOffOfADepositNoExchangeHoldsUnderItsAddress() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOffOfADepositNoExchangeHolds());

      // when
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-address", body(APPROVE_REASON));

      // then
      assertThat(postingRequests(pending, 1)).extracting(PostingRequestedEvent::exchangeId,
        PostingRequestedEvent::depositAddress)
        .containsExactly(tuple(null, WRITE_OFF_DEPOSIT_ADDRESS));
    }

    @Test
    void shouldAnswerAReplayAndPostOnce() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      var first = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-replay",
        body(APPROVE_REASON));

      // when
      var second = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-replay",
        body(APPROVE_REASON));

      // then
      assertThat(second.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(second, WriteOffResponse.class))
        .isEqualTo(responseReader.read(first, WriteOffResponse.class));
      assertThat(onlyPostingRequests(pending)).hasSize(1);
      assertThat(actionsOn(pending)).hasSize(1);
    }

    @Test
    void shouldRefuseASecondApprovalUnderAnotherKey() throws Exception {
      // given
      var approved = writeOffs.save(approvedWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, approved.publicId(), BOB_KEY, "op-approve-again",
        body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.WRITE_OFF_ACTION_NOT_OFFERED,
        "Write-off %s offers no APPROVE in status POSTING_TRIGGERED".formatted(approved.publicId()));
      assertUnchanged(approved);
    }

    @Test
    void shouldRefuseAKeyReusedWithAnotherReason() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-reused", body(APPROVE_REASON));

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-reused",
        body("Another reason"));

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-approve-reused was already used for a different write-off order");
      assertThat(onlyPostingRequests(pending)).hasSize(1);
      assertThat(actionsOn(pending)).hasSize(1);
    }

    @Test
    void shouldApplyOneOfTwoApprovalsSentAtOnce() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      var barrier = new CyclicBarrier(2);
      Callable<Integer> alice = () -> orderAfter(barrier, OpsRoutes.APPROVE_WRITE_OFF, pending, ALICE_KEY,
        "op-approve-alice");
      Callable<Integer> bob = () -> orderAfter(barrier, OpsRoutes.APPROVE_WRITE_OFF, pending, BOB_KEY,
        "op-approve-bob");

      // when
      var statuses = race(alice, bob);

      // then
      assertThat(statuses).containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.CONFLICT.value());
      assertThat(onlyPostingRequests(pending)).hasSize(1);
      assertThat(actionsOn(pending)).hasSize(1);
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownWriteOff() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, unknown, ALICE_KEY, "op-approve-unknown",
        body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.WRITE_OFF_NOT_FOUND,
        "No write-off has the ID " + unknown);
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidWriteOffOrderRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndRecordNothing(WriteOffOrderRequest request, Map<String, List<String>> errors)
      throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-invalid",
        objectMapper.writeValueAsString(request));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-surrogate",
        "{\"reason\": \"Checked \\ud800 twice\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertUnchanged(pending);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "a23456789012345678901234567890123456z"})
    void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, key, body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAnApprovalWithoutAKey() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, null, body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAPathIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/write-offs/not-a-uuid/approval")
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-path")
        .contentType(MediaType.APPLICATION_JSON).content(body(APPROVE_REASON))).andReturn();

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST);
    }

    @Test
    void shouldRefuseTheApprovalWithoutAnOperatorKey() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = mockMvc.perform(post(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId())
        .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-no-operator").contentType(MediaType.APPLICATION_JSON)
        .content(body(APPROVE_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
      assertUnchanged(pending);
    }
  }

  @Nested
  class WhenRejecting {

    @Test
    void shouldRejectTheWriteOffPostNothingAndRecordTheRejection() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.REJECT_WRITE_OFF, pending.publicId(), BOB_KEY, "op-reject-1",
        body(REJECT_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, WriteOffResponse.class).status()).isEqualTo(WriteOffStatus.REJECTED);
      assertNothingPosted(pending);
      assertThat(actionsOn(pending)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, BOB, OperatorActionType.REJECT_WRITE_OFF, SubjectType.WRITE_OFF,
          pending.publicId().toString(), REJECT_REASON, Instant.EPOCH));
    }

    @Test
    void shouldRefuseToApproveAWriteOffRejectedBefore() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.REJECT_WRITE_OFF, pending.publicId(), BOB_KEY, "op-reject-first", body(REJECT_REASON));

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-rejected",
        body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.WRITE_OFF_ACTION_NOT_OFFERED,
        "Write-off %s offers no APPROVE in status REJECTED".formatted(pending.publicId()));
      assertNothingPosted(pending);
      assertThat(actionsOn(pending)).extracting(OperatorActionResponse::action)
        .containsExactly(OperatorActionType.REJECT_WRITE_OFF);
    }

    @Test
    void shouldAnswerARejectionReplayAndRecordItOnce() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      var first = order(OpsRoutes.REJECT_WRITE_OFF, pending.publicId(), BOB_KEY, "op-reject-replay",
        body(REJECT_REASON));

      // when
      var second = order(OpsRoutes.REJECT_WRITE_OFF, pending.publicId(), BOB_KEY, "op-reject-replay",
        body(REJECT_REASON));

      // then
      assertThat(responseReader.read(second, WriteOffResponse.class))
        .isEqualTo(responseReader.read(first, WriteOffResponse.class));
      assertThat(actionsOn(pending)).extracting(OperatorActionResponse::action)
        .containsExactly(OperatorActionType.REJECT_WRITE_OFF);
    }

    @Test
    void shouldRefuseARejectionUnderTheKeyOfAnApproval() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-then-reject",
        body(APPROVE_REASON));

      // when
      var result = order(OpsRoutes.REJECT_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-then-reject",
        body(APPROVE_REASON));

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-approve-then-reject was already used for a different write-off order");
      assertThat(actionsOn(pending)).extracting(OperatorActionResponse::action)
        .containsExactly(OperatorActionType.APPROVE_WRITE_OFF);
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownWriteOff() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = order(OpsRoutes.REJECT_WRITE_OFF, unknown, BOB_KEY, "op-reject-unknown", body(REJECT_REASON));

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.WRITE_OFF_NOT_FOUND,
        "No write-off has the ID " + unknown);
    }

    @Test
    void shouldRefuseToRejectAWriteOffAlreadySent() throws Exception {
      // given
      var approved = writeOffs.save(approvedWriteOff());

      // when
      var result = order(OpsRoutes.REJECT_WRITE_OFF, approved.publicId(), BOB_KEY, "op-reject-sent",
        body(REJECT_REASON));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.WRITE_OFF_ACTION_NOT_OFFERED,
        "Write-off %s offers no REJECT in status POSTING_TRIGGERED".formatted(approved.publicId()));
      assertUnchanged(approved);
    }
  }

  @Nested
  class WhenRetryingAPosting {

    @Test
    void shouldRetryARefusedPostingUnderTheNextNumberAndRecordTheRetry() throws Exception {
      // given
      var refused = writeOffs.save(refusedWriteOff());

      // when
      var result = order(OpsRoutes.RETRY_WRITE_OFF_POSTING, refused.publicId(), ALICE_KEY, "op-retry-1",
        body(RETRY_REASON));

      // then
      assertThat(responseReader.read(result, WriteOffResponse.class).postingReference())
        .isEqualTo(retriedReference(refused, 2));
      assertThat(postingRequests(refused, 1)).extracting(PostingRequestedEvent::reference)
        .containsExactly(retriedReference(refused, 2));
      assertThat(actionsOn(refused)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_WRITE_OFF_POSTING,
          SubjectType.WRITE_OFF, refused.publicId().toString(), RETRY_REASON, Instant.EPOCH));
    }

    @Test
    void shouldRetryAPostingRefusedTwiceUnderTheThirdNumber() throws Exception {
      // given
      var refusedTwice = writeOffs.save(refusedAgainWriteOff());

      // when
      order(OpsRoutes.RETRY_WRITE_OFF_POSTING, refusedTwice.publicId(), ALICE_KEY, "op-retry-third",
        body(RETRY_REASON));

      // then
      assertThat(postingRequests(refusedTwice, 1)).extracting(PostingRequestedEvent::reference)
        .containsExactly(retriedReference(refusedTwice, 3));
    }

    @Test
    void shouldRefuseARetryOfAWriteOffNotRefused() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.RETRY_WRITE_OFF_POSTING, pending.publicId(), ALICE_KEY, "op-retry-pending",
        body(RETRY_REASON));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.WRITE_OFF_ACTION_NOT_OFFERED,
        "Write-off %s offers no RETRY in status PENDING".formatted(pending.publicId()));
      assertUnchanged(pending);
    }
  }

  @Nested
  class WhenLedgerServiceAnswers {

    private KafkaTestProducer producer;

    @BeforeEach
    void openProducer() {
      producer = new KafkaTestProducer(kafkaBrokers);
    }

    @AfterEach
    void closeProducer() {
      producer.close();
    }

    @Test
    void shouldCompleteARetriedWriteOffAndIgnoreALateResultOfTheRefusedReference() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-flow-approve", body(APPROVE_REASON));
      var first = postingRequests(pending, 1).getFirst();
      answer(first, PostingOutcome.REFUSED);
      awaitStatus(pending, WriteOff.Status.POSTING_FAILED);
      order(OpsRoutes.RETRY_WRITE_OFF_POSTING, pending.publicId(), BOB_KEY, "op-flow-retry", body(RETRY_REASON));
      var retried = postingRequests(pending, 2).getLast();
      answer(retried, PostingOutcome.POSTED);
      awaitStatus(pending, WriteOff.Status.POSTING_COMPLETED);

      // when
      answer(first, PostingOutcome.POSTED);

      // then
      await().during(NOTHING_WITHIN).atMost(NOTHING_WITHIN.plusSeconds(5))
        .until(() -> statusOf(pending) == WriteOff.Status.POSTING_COMPLETED);
      var completed = writeOffs.findByPublicId(pending.publicId()).orElseThrow();
      assertThat(list("").content()).containsExactly(new WriteOffResponse(pending.publicId(), SOME_EXCHANGE_ID, null,
        btc("0.01"), WRITE_OFF_REASON, WRITE_OFF_ORIGIN, entries(), WriteOffStatus.POSTING_COMPLETED,
        retriedReference(pending, 2), SOME_DEPOSIT_CLOCK.instant(),
        completed.statusHistory().getLast().changedAt().toInstant()));
      assertThat(actionsOn(pending)).extracting(OperatorActionResponse::action)
        .containsExactlyInAnyOrder(OperatorActionType.APPROVE_WRITE_OFF, OperatorActionType.RETRY_WRITE_OFF_POSTING);
    }

    @Test
    void shouldCompleteAWriteOffPostedUnderItsFixedReference() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-post-approve", body(APPROVE_REASON));
      var request = postingRequests(pending, 1).getFirst();

      // when
      answer(request, PostingOutcome.POSTED);

      // then
      awaitStatus(pending, WriteOff.Status.POSTING_COMPLETED);
      assertThat(request.reference()).isEqualTo(firstReference(pending));
    }

    @Test
    void shouldAnswerAnApprovalReplayedAfterThePostingWithTheCompletedWriteOff() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());
      order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-post-replay", body(APPROVE_REASON));
      answer(postingRequests(pending, 1).getFirst(), PostingOutcome.POSTED);
      awaitStatus(pending, WriteOff.Status.POSTING_COMPLETED);

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-post-replay",
        body(APPROVE_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, WriteOffResponse.class).status())
        .isEqualTo(WriteOffStatus.POSTING_COMPLETED);
      assertThat(onlyPostingRequests(pending)).hasSize(1);
      assertThat(actionsOn(pending)).hasSize(1);
    }

    @Test
    void shouldDeadLetterAResultForAWriteOffNoOneHas() {
      // given
      var reference = UUID.randomUUID() + ":WRITE_OFF_POSTING_TRIGGERED";
      var result = new PostingProcessedEvent(SOME_EXCHANGE_ID, null, reference, PostingOutcome.POSTED,
        UUID.randomUUID(), null);

      // when
      producer.send(resultTopic, SOME_EXCHANGE_ID.toString(), objectMapper.writeValueAsString(result));

      // then
      try (var deadLetters = new KafkaTestTopic(kafkaBrokers, resultTopic + EventRouting.DEAD_LETTER_SUFFIX)) {
        assertThat(deadLetters.await(record -> record.value().contains(reference), 1, RELAYED_WITHIN)).hasSize(1);
      }
    }

    private void answer(PostingRequestedEvent request, PostingOutcome outcome) {
      var result = new PostingProcessedEvent(request.exchangeId(), request.depositAddress(), request.reference(),
        outcome, outcome == PostingOutcome.POSTED ? UUID.randomUUID() : null,
        outcome == PostingOutcome.REFUSED ? RefusalReason.UNBALANCED : null);
      producer.send(resultTopic, Objects.requireNonNull(request.exchangeId()).toString(),
        objectMapper.writeValueAsString(result));
    }

    private void awaitStatus(WriteOff writeOff, WriteOff.Status status) {
      await().atMost(RELAYED_WITHIN).until(() -> statusOf(writeOff) == status);
    }
  }

  @Nested
  class WhenTheActionCannotBeRecorded {

    private static final String REFUSED_REASON = "The audit trail refuses this reason";

    @BeforeEach
    void refuseOneReason() {
      jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_write_off_reason "
        + "check (reason <> '" + REFUSED_REASON + "')");
    }

    @AfterEach
    void acceptEveryReason() {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_write_off_reason");
    }

    @Test
    void shouldLeaveTheWriteOffPendingAndPostNothing() throws Exception {
      // given
      var pending = writeOffs.save(pendingWriteOff());

      // when
      var result = order(OpsRoutes.APPROVE_WRITE_OFF, pending.publicId(), ALICE_KEY, "op-approve-refused",
        body(REFUSED_REASON));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(pending);
    }
  }

  private static List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      var statuses = new ArrayList<Integer>();
      for (var answer : executor.invokeAll(List.of(first, second), 30, TimeUnit.SECONDS)) {
        statuses.add(answer.get());
      }
      return statuses;
    }
  }

  private int orderAfter(CyclicBarrier barrier, String route, WriteOff writeOff, String operatorKey, String key)
    throws Exception {
    barrier.await(10, TimeUnit.SECONDS);
    return order(route, writeOff.publicId(), operatorKey, key, body(APPROVE_REASON)).getResponse().getStatus();
  }

  private static CryptoAmountResponse btc(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.BTC);
  }

  private static List<OpsPostingEntryResponse> entries() {
    return List.of(new OpsPostingEntryResponse(LedgerAccount.LOSSES, EntrySide.DEBIT, btc("0.01")),
      new OpsPostingEntryResponse(LedgerAccount.CUSTODY, EntrySide.CREDIT, btc("0.01")));
  }

  private String body(String reason) {
    return objectMapper.writeValueAsString(new WriteOffOrderRequest(reason));
  }

  private MvcResult order(String route, UUID publicId, String operatorKey, @Nullable String key, String body)
    throws Exception {
    var request = post(route, publicId).header(HttpHeaders.AUTHORIZATION, bearer(operatorKey))
      .contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key);
    }
    return mockMvc.perform(request).andReturn();
  }

  private WriteOff.Status statusOf(WriteOff writeOff) {
    return writeOffs.findByPublicId(writeOff.publicId()).orElseThrow().getCurrentState();
  }

  private List<PostingRequestedEvent> postingRequests(WriteOff writeOff, int count) {
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      return topic.await(record -> isPostingFor(writeOff, record.value()), count, RELAYED_WITHIN).stream()
        .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class)).toList();
    }
  }

  private List<PostingRequestedEvent> onlyPostingRequests(WriteOff writeOff) {
    postingRequests(writeOff, 1);
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      return topic.readFor(record -> isPostingFor(writeOff, record.value()), NOTHING_WITHIN).stream()
        .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class)).toList();
    }
  }

  private boolean isPostingFor(WriteOff writeOff, String value) {
    return objectMapper.readValue(value, PostingRequestedEvent.class).reference()
      .startsWith(writeOff.publicId() + ":");
  }

  private void assertNothingPosted(WriteOff writeOff) {
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      assertThat(topic.readFor(record -> isPostingFor(writeOff, record.value()), NOTHING_WITHIN)).isEmpty();
    }
  }

  private void assertUnchanged(WriteOff writeOff) throws Exception {
    assertThat(writeOffs.findByPublicId(writeOff.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version").isEqualTo(writeOff);
    assertThat(actionsOn(writeOff)).isEmpty();
    assertNothingPosted(writeOff);
  }

  private ReadPage list(String query) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.WRITE_OFFS + query)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ReadPage.class);
  }

  private List<OperatorActionResponse> actionsOn(WriteOff writeOff) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.WRITE_OFF.name())
      .param("subject", writeOff.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  private void assertRefused(MvcResult result, HttpStatus status, String code) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status.value());
    assertThat(responseReader.read(result, ApiError.class).code()).isEqualTo(code);
  }
}
