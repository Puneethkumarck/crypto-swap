package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_ALL;
import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.api.model.OpsFixtures.SOME_PAUSE_REASON;
import static com.cryptoswap.exchange.api.model.OpsFixtures.pauseRequestBuilder;
import static com.cryptoswap.exchange.api.model.OpsFixtures.resumeRequestBuilder;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.UNKNOWN_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.CreationPauseResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.fixtures.InvalidCreationPauseRequestProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// The creation-pause spec's routes, called as an operator with a key of the test profile (ADR-0025).
class CreationPauseControllerIntegrationTest extends RestControllerAbstractTest {

  // What a page says of itself, apart from its entries.
  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record ReadPage(List<CreationPauseResponse> content, PageMetadata page) {
  }

  private final JdbcTemplate jdbcTemplate;

  @Autowired
  CreationPauseControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
  }

  // Before and after, so no pause is left for another class that shares the context.
  @BeforeEach
  @AfterEach
  void clearPausesAndActions() {
    jdbcTemplate.update("delete from exchange_creation_pause");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Nested
  class WhenPausing {

    @Test
    void shouldPauseOnePairForTheOperatorOfTheKey() throws Exception {
      // given
      var before = Instant.now();

      // when
      var result = send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
      var paused = list();
      assertThat(paused).usingRecursiveComparison().ignoringFields("pausedAt")
        .isEqualTo(List.of(new CreationPauseResponse(Asset.BTC, Asset.ETH, ALICE, SOME_PAUSE_REASON, before)));
      assertThat(paused.getFirst().pausedAt()).isBetween(before, Instant.now());
    }

    @Test
    void shouldPauseAllPairs() throws Exception {
      // when
      var result = send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
      assertThat(list()).usingRecursiveComparison().ignoringFields("pausedAt")
        .isEqualTo(List.of(new CreationPauseResponse(null, null, ALICE, SOME_PAUSE_REASON, Instant.EPOCH)));
    }

    @Test
    void shouldKeepTheFirstPauseWhenPausedAgain() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
      var first = list();

      // when
      var result = send(OpsRoutes.PAUSE_CREATION, BOB_KEY, pauseRequestBuilder().reason("Volatility").build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
      assertThat(list()).usingRecursiveComparison().isEqualTo(first);
      assertThat(actionsRecorded()).isEqualTo(1);
    }

    @Test
    void shouldPauseOnlyTheOrderedPair() throws Exception {
      // when
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // then
      assertThat(list()).extracting(CreationPauseResponse::send, CreationPauseResponse::receive)
        .containsExactly(tuple(Asset.BTC, Asset.ETH));
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidCreationPauseRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndPauseNothing(CreationPauseRequest request, Map<String, List<String>> errors)
      throws Exception {
      // when
      var result = send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertThat(list()).isEmpty();
    }

    // A raw JSON escape, so the lone surrogate is what the service reads (learnings, #37).
    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // when
      var result = sendJson(OpsRoutes.PAUSE_CREATION, ALICE_KEY,
        "{\"send\": \"BTC\", \"receive\": \"ETH\", \"reason\": \"Venue \\ud800 outage\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldRefuseTheSameAssetOnBothSides() throws Exception {
      // when
      var result = send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, pauseRequestBuilder().receive(Asset.BTC).build());

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR,
        "A pair needs two different Assets, got BTC and BTC");
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldRefuseAnUnknownAsset() throws Exception {
      // when
      var result = sendJson(OpsRoutes.PAUSE_CREATION, ALICE_KEY,
        "{\"send\": \"DOGE\", \"receive\": \"ETH\", \"reason\": \"Venue outage\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
        "Unknown Asset; the Assets are BTC, ETH, USDT and USDC");
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldTakeTheOperatorFromTheKeyNeverFromTheBody() throws Exception {
      // when
      sendJson(OpsRoutes.PAUSE_CREATION, BOB_KEY,
        "{\"send\": \"BTC\", \"receive\": \"ETH\", \"reason\": \"Venue outage\", \"operator\": \"ops-alice\"}");

      // then
      assertThat(list()).extracting(CreationPauseResponse::pausedBy).containsExactly(BOB);
    }
  }

  @Nested
  class WhenResuming {

    @Test
    void shouldResumeAPausedPair() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // when
      var result = send(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldResumeAllPairsButNotAPairPausedOnItsOwn() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // when
      send(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().send(null).receive(null).build());

      // then
      assertThat(list()).extracting(CreationPauseResponse::send, CreationPauseResponse::receive)
        .containsExactly(tuple(Asset.BTC, Asset.ETH));
    }

    @Test
    void shouldResumeAPairButNotAllPairs() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // when
      send(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());

      // then
      assertThat(list()).extracting(CreationPauseResponse::send).containsExactly((Asset) null);
    }

    @Test
    void shouldListTheNewPauseAfterAResume() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
      send(OpsRoutes.RESUME_CREATION, ALICE_KEY, resumeRequestBuilder().build());

      // when
      send(OpsRoutes.PAUSE_CREATION, BOB_KEY, pauseRequestBuilder().reason("Volatility").build());

      // then
      assertThat(list()).extracting(CreationPauseResponse::pausedBy, CreationPauseResponse::reason)
        .containsExactly(tuple(BOB, "Volatility"));
    }

    @Test
    void shouldChangeAndRecordNothingForAPairNeverPaused() throws Exception {
      // when
      var result = send(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
      assertThat(list()).isEmpty();
      assertThat(actionsRecorded()).isZero();
    }

    @Test
    void shouldRefuseAResumeWithoutAReason() throws Exception {
      // when
      var result = send(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().reason(" ").build());

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must not be blank")));
    }
  }

  @Nested
  class WhenListing {

    @Test
    void shouldListNothingWhenNothingIsPaused() throws Exception {
      // when
      var actual = read(pauses());

      // then
      assertThat(actual).isEqualTo(new ReadPage(List.of(), new PageMetadata(20, 0, 0, 0)));
    }

    @Test
    void shouldListOnePageAtATime() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, pauseRequestBuilder().send(Asset.ETH).receive(Asset.BTC).build());
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // when
      var actual = read(pauses().param("page", "1").param("size", "2"));

      // then
      assertThat(actual.page()).isEqualTo(new PageMetadata(2, 1, 3, 2));
      assertThat(actual.content()).extracting(CreationPauseResponse::send, CreationPauseResponse::receive)
        .containsExactly(tuple(Asset.ETH, Asset.BTC));
    }

    @ParameterizedTest
    @CsvSource({"size, 101", "size, 0", "page, -1", "size, x", "page, 21474837"})
    void shouldRefuseAPageOutOfBounds(String name, String value) throws Exception {
      // when
      var result = mockMvc.perform(pauses().param(name, value)).andReturn();

      // then
      var body = objectMapper.readValue(result.getResponse().getContentAsString(), JsonNode.class);
      assertThat(Map.of("status", result.getResponse().getStatus(), "code", body.get("code").asString()))
        .isEqualTo(Map.of("status", 400, "code", ErrorCodes.INVALID_REQUEST));
    }

    @Test
    void shouldListAllPairsFirstThenThePairsByReference() throws Exception {
      // given
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, pauseRequestBuilder().send(Asset.ETH).receive(Asset.BTC).build());
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);
      send(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

      // when
      var actual = list();

      // then
      assertThat(actual).extracting(CreationPauseResponse::send, CreationPauseResponse::receive).containsExactly(
        tuple(null, null), tuple(Asset.BTC, Asset.ETH),
        tuple(Asset.ETH, Asset.BTC));
    }
  }

  @Nested
  class WhenRacing {

    // Both operators wait at the barrier, so their first pauses of the pair reach the service together.
    // One is kept; the other is answered 204 (it found the pair paused) or 409 (it lost the race).
    @Test
    void shouldKeepOneOfTwoFirstPausesSentAtOnce() throws Exception {
      // given
      var barrier = new CyclicBarrier(2);
      Callable<Integer> alice = () -> pauseAfter(barrier, ALICE_KEY);
      Callable<Integer> bob = () -> pauseAfter(barrier, BOB_KEY);

      // when
      var statuses = race(alice, bob);

      // then
      assertThat(statuses).contains(HttpStatus.NO_CONTENT.value())
        .allMatch(status -> status == HttpStatus.NO_CONTENT.value() || status == HttpStatus.CONFLICT.value());
      assertThat(list()).hasSize(1);
      assertThat(actionsRecorded()).isEqualTo(1);
    }

    private int pauseAfter(CyclicBarrier barrier, String key) throws Exception {
      barrier.await(10, TimeUnit.SECONDS);
      var result = send(OpsRoutes.PAUSE_CREATION, key, PAUSE_BTC_ETH);
      if (result.getResponse().getStatus() == HttpStatus.CONFLICT.value()) {
        assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CONCURRENT_CHANGE,
          "The creation pause of BTC-ETH was changed at the same moment; send the change again");
      }
      return result.getResponse().getStatus();
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
      try (var executor = Executors.newFixedThreadPool(2)) {
        var statuses = new ArrayList<Integer>();
        for (var answer : executor.invokeAll(List.of(first, second), 30, TimeUnit.SECONDS)) {
          statuses.add(answer.get());
        }
        return statuses;
      }
    }
  }

  @Nested
  class WhenNotAdmitted {

    @ParameterizedTest
    @ValueSource(strings = {OpsRoutes.PAUSE_CREATION, OpsRoutes.RESUME_CREATION})
    void shouldRefuseAChangeWithoutAKeyAndChangeNothing(String route) throws Exception {
      // when
      var result = mockMvc.perform(post(route).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(PAUSE_BTC_ETH))).andReturn();

      // then
      assertNotAdmitted(result);
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldRefuseAChangeWithAnUnknownKey() throws Exception {
      // when
      var result = send(OpsRoutes.PAUSE_CREATION, UNKNOWN_KEY, PAUSE_BTC_ETH);

      // then
      assertNotAdmitted(result);
      assertThat(list()).isEmpty();
    }

    @Test
    void shouldRefuseTheListWithoutAKey() throws Exception {
      // when
      var result = mockMvc.perform(get(OpsRoutes.CREATION_PAUSES)).andReturn();

      // then
      assertNotAdmitted(result);
    }
  }

  private MvcResult send(String route, String key, CreationPauseRequest request) throws Exception {
    return sendJson(route, key, objectMapper.writeValueAsString(request));
  }

  private MvcResult sendJson(String route, String key, String body) throws Exception {
    return mockMvc.perform(post(route).header(HttpHeaders.AUTHORIZATION, bearer(key))
      .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private List<CreationPauseResponse> list() throws Exception {
    return read(pauses()).content();
  }

  private MockHttpServletRequestBuilder pauses() {
    return get(OpsRoutes.CREATION_PAUSES).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY));
  }

  private ReadPage read(MockHttpServletRequestBuilder request) throws Exception {
    var result = mockMvc.perform(request).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ReadPage.class);
  }

  private @Nullable Integer actionsRecorded() {
    return jdbcTemplate.queryForObject("select count(*) from exchange_operator_action", Integer.class);
  }

  private void assertNotAdmitted(MvcResult result) throws Exception {
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }
}
