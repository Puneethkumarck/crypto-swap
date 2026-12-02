package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_ALL;
import static com.cryptoswap.exchange.api.model.OpsFixtures.PAUSE_BTC_ETH;
import static com.cryptoswap.exchange.api.model.OpsFixtures.SOME_PAUSE_REASON;
import static com.cryptoswap.exchange.api.model.OpsFixtures.SOME_RESUME_REASON;
import static com.cryptoswap.exchange.api.model.OpsFixtures.resumeRequestBuilder;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.operatorAction;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

// The operator-audit-trail spec's read route, with actions recorded through the creation-pause routes.
class OperatorActionControllerIntegrationTest extends RestControllerAbstractTest {

  private final JdbcTemplate jdbcTemplate;
  private final OperatorActionRepository operatorActions;

  @Autowired
  OperatorActionControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    OperatorActionRepository operatorActions) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.operatorActions = operatorActions;
  }

  // What a page says of itself, apart from its entries.
  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record ReadPage(List<OperatorActionResponse> content, PageMetadata page) {
  }

  // Before and after, so no pause is left for another class that shares the context.
  @BeforeEach
  @AfterEach
  void clearPausesAndActions() {
    jdbcTemplate.update("delete from exchange_creation_pause");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Test
  void shouldReadASubjectsActionsNewestFirst() throws Exception {
    // given
    var before = Instant.now();
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
    change(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);

    // when
    var actual = read(actions().param("subjectType", "CREATION").param("subject", "BTC-ETH"));

    // then
    var expected = new ReadPage(List.of(
      new OperatorActionResponse(UUID.randomUUID(), BOB, OperatorActionType.RESUME_CREATION, SubjectType.CREATION,
        "BTC-ETH", SOME_RESUME_REASON, before),
      new OperatorActionResponse(UUID.randomUUID(), ALICE, OperatorActionType.PAUSE_CREATION, SubjectType.CREATION,
        "BTC-ETH", SOME_PAUSE_REASON, before)),
      new PageMetadata(20, 0, 2, 1));
    assertThat(actual).usingRecursiveComparison().ignoringFields("content.id", "content.actedAt").isEqualTo(expected);
    assertThat(actual.content()).allSatisfy(action -> assertThat(action.actedAt()).isBetween(before, Instant.now()));
  }

  @Test
  void shouldReadTheActionsOnAllPairs() throws Exception {
    // given
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_ALL);

    // when
    var actual = read(actions().param("subjectType", "CREATION").param("subject", "ALL"));

    // then
    assertThat(actual.content()).extracting(OperatorActionResponse::subject).containsExactly("ALL");
  }

  @Test
  void shouldReadNothingForASubjectNothingWasDoneTo() throws Exception {
    // when
    var actual = read(actions().param("subjectType", "CREATION").param("subject", "ETH-BTC"));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new ReadPage(List.of(), new PageMetadata(20, 0, 0, 0)));
  }

  // No Ops Console action on one Exchange exists yet (#36 only reads), so the action is recorded through the
  // repository, under the subject type and reference such an action uses.
  @Test
  void shouldReadTheActionsOfAnExchangeByItsExchangeId() throws Exception {
    // given
    var exchangeAction = operatorActions.save(operatorAction(ALICE_USER,
      com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType.PAUSE_CREATION,
      new OperatorActionSubject(com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType.EXCHANGE,
        SOME_EXCHANGE_ID.toString()),
      SOME_ACTION_TIME_IN_MICROS));
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);

    // when
    var actual = read(actions().param("subjectType", "EXCHANGE").param("subject", SOME_EXCHANGE_ID.toString()));

    // then
    assertThat(actual).isEqualTo(new ReadPage(List.of(new OperatorActionResponse(exchangeAction.publicId(), ALICE,
      OperatorActionType.PAUSE_CREATION, SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString(), SOME_REASON,
      SOME_ACTION_TIME_IN_MICROS)), new PageMetadata(20, 0, 1, 1)));
  }

  @Test
  void shouldReadNothingForAnExchangeNoOperatorActedOn() throws Exception {
    // when
    var actual = read(actions().param("subjectType", "EXCHANGE").param("subject", SOME_EXCHANGE_ID.toString()));

    // then
    assertThat(actual).isEqualTo(new ReadPage(List.of(), new PageMetadata(20, 0, 0, 0)));
  }

  @Test
  void shouldReadOnePageAtATime() throws Exception {
    // given
    change(OpsRoutes.PAUSE_CREATION, ALICE_KEY, PAUSE_BTC_ETH);
    change(OpsRoutes.RESUME_CREATION, BOB_KEY, resumeRequestBuilder().build());
    change(OpsRoutes.PAUSE_CREATION, BOB_KEY, PAUSE_BTC_ETH);

    // when
    var actual = read(actions().param("subjectType", "CREATION").param("subject", "BTC-ETH").param("size", "2")
      .param("page", "1"));

    // then
    assertThat(actual.page()).isEqualTo(new PageMetadata(2, 1, 3, 2));
    assertThat(actual.content()).extracting(OperatorActionResponse::operator, OperatorActionResponse::action)
      .containsExactly(tuple(ALICE, OperatorActionType.PAUSE_CREATION));
  }

  @ParameterizedTest
  @CsvSource({"size, 101", "size, 0", "page, -1", "size, x", "page, 21474837", "page, 2147483647"})
  void shouldRefuseAPageOutOfBounds(String name, String value) throws Exception {
    // when
    var result = mockMvc.perform(actions().param("subjectType", "CREATION").param("subject", "BTC-ETH")
      .param(name, value)).andReturn();

    // then
    assertInvalid(result);
  }

  // The last page whose first entry Spring Data can still address with the largest size.
  @Test
  void shouldReadTheLastPageAsEmpty() throws Exception {
    // when
    var actual = read(actions().param("subjectType", "CREATION").param("subject", "BTC-ETH")
      .param("page", "21474836").param("size", "100"));

    // then
    assertThat(actual.content()).isEmpty();
  }

  @Test
  void shouldRefuseAMissingSubject() throws Exception {
    // when
    var result = mockMvc.perform(actions().param("subjectType", "CREATION")).andReturn();

    // then
    assertInvalid(result);
  }

  @Test
  void shouldRefuseAMissingSubjectType() throws Exception {
    // when
    var result = mockMvc.perform(actions().param("subject", "BTC-ETH")).andReturn();

    // then
    assertInvalid(result);
  }

  @Test
  void shouldRefuseAnUnknownSubjectType() throws Exception {
    // when
    var result = mockMvc.perform(actions().param("subjectType", "EXCHANGES").param("subject", "BTC-ETH")).andReturn();

    // then
    assertInvalid(result);
  }

  @ParameterizedTest
  @ValueSource(strings = {" ", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
  void shouldRefuseABlankOrTooLongSubject(String subject) throws Exception {
    // when
    var result = mockMvc.perform(actions().param("subjectType", "CREATION").param("subject", subject)).andReturn();

    // then
    assertInvalid(result);
  }

  @Test
  void shouldRefuseAReadWithoutAKey() throws Exception {
    // when
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).param("subjectType", "CREATION")
      .param("subject", "BTC-ETH")).andReturn();

    // then
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }

  private MockHttpServletRequestBuilder actions() {
    return get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY));
  }

  private ReadPage read(MockHttpServletRequestBuilder request) throws Exception {
    var result = mockMvc.perform(request).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ReadPage.class);
  }

  private void change(String route, String key, CreationPauseRequest request) throws Exception {
    var result = mockMvc.perform(post(route).header(HttpHeaders.AUTHORIZATION, bearer(key))
      .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(request))).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
  }

  private void assertInvalid(MvcResult result) throws Exception {
    var body = objectMapper.readValue(result.getResponse().getContentAsString(), JsonNode.class);
    assertThat(Map.of("status", result.getResponse().getStatus(), "code", body.get("code").asString()))
      .isEqualTo(Map.of("status", 400, "code", ErrorCodes.INVALID_REQUEST));
  }
}
