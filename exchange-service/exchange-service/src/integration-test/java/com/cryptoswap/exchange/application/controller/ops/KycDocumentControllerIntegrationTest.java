package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.uniqueHeldExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.api.model.KycDocumentLinkRequest;
import com.cryptoswap.exchange.api.model.KycDocumentLinkResponse;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class KycDocumentControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String SOME_DOCUMENT = "kyc/passport-1.pdf";
  private static final String SOME_REASON = "Passport sent to support";

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  KycDocumentControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    ExchangeRepository exchanges) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.exchanges = exchanges;
  }

  @BeforeEach
  @AfterEach
  void clearActions() {
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Test
  void shouldLinkTheDocumentInComplianceServiceAndRecordTheAction() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    linked(held, "kyc-link");

    // when
    var result = link(held.publicId(), "kyc-link", SOME_DOCUMENT);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(responseReader.read(result, KycDocumentLinkResponse.class))
      .isEqualTo(new KycDocumentLinkResponse(held.publicId(), SOME_DOCUMENT));
    assertThat(actionsOn(held)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.LINK_KYC_DOCUMENT, SubjectType.EXCHANGE,
        held.publicId().toString(), SOME_REASON, Instant.EPOCH));
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version").isEqualTo(held);
  }

  @Test
  void shouldRecordOneActionForALinkSentAgain() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    linked(held, "kyc-replay");
    link(held.publicId(), "kyc-replay", SOME_DOCUMENT);

    // when
    var result = link(held.publicId(), "kyc-replay", SOME_DOCUMENT);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(actionsOn(held)).hasSize(1);
  }

  @Test
  void shouldRefuseAKeyComplianceServiceHoldsForAnotherDocument() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    complianceService.review().refusesKyc(held.publicId(), 422,
      complianceApiError("CSW-CMP-0008", "Unprocessable Entity"));

    // when
    var result = link(held.publicId(), "kyc-reused", SOME_DOCUMENT);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "The Idempotency-Key kyc-reused was already used in compliance-service for a different request");
    assertThat(actionsOn(held)).isEmpty();
  }

  @Test
  void shouldRefuseADocumentReferenceWithSpacesAroundIt() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = link(held.publicId(), "kyc-spaces", " kyc/passport-1.pdf ");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("documentReference", List.of("must not start or end with a space")));
    assertThat(complianceService.review().kycCalls(held.publicId())).isZero();
  }

  @Test
  void shouldRefuseARequestWithoutAKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = mockMvc.perform(post(OpsRoutes.EXCHANGE_KYC_DOCUMENTS, held.publicId())
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).contentType(MediaType.APPLICATION_JSON)
      .content(body(SOME_DOCUMENT))).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required header 'Idempotency-Key' is not present.");
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
    // given
    var unknown = UUID.randomUUID();

    // when
    var result = link(unknown, "kyc-unknown", SOME_DOCUMENT);

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
      "No Exchange has the Exchange ID %s".formatted(unknown));
    assertThat(complianceService.review().kycCalls(unknown)).isZero();
  }

  private void linked(Exchange exchange, String key) {
    complianceService.review().linksKyc(exchange.publicId(), key,
      new com.cryptoswap.compliance.api.model.KycDocumentLinkRequest(SOME_DOCUMENT, ALICE));
  }

  private MvcResult link(UUID exchangeId, String key, String document) throws Exception {
    return mockMvc.perform(post(OpsRoutes.EXCHANGE_KYC_DOCUMENTS, exchangeId)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .contentType(MediaType.APPLICATION_JSON).content(body(document))).andReturn();
  }

  private String body(String document) {
    return objectMapper.writeValueAsString(new KycDocumentLinkRequest(document, SOME_REASON));
  }

  private List<OperatorActionResponse> actionsOn(Exchange exchange) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.EXCHANGE.name())
      .param("subject", exchange.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }
}
