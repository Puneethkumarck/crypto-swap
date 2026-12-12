package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.UNKNOWN_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class RouteAdmissionIntegrationTest extends RestControllerAbstractTest {

  private static final String OPS_LIST = "/ops/v1/creation-pauses";

  private final RequestMappingHandlerMapping handlerMapping;

  @Autowired
  RouteAdmissionIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
    super(objectMapper, mockMvc);
    this.handlerMapping = handlerMapping;
  }

  @Test
  void shouldMapOnlyThePinnedGuestAndOpsRoutes() {
    // when
    var actual = new ArrayList<String>();
    handlerMapping.getHandlerMethods().forEach((info, handler) -> {
      if (handler.getBeanType().getPackageName().startsWith("com.cryptoswap.")) {
        info.getPatternValues().forEach(path -> actual.add(info.getMethodsCondition().getMethods() + " " + path));
      }
    });

    // then
    assertThat(actual).containsExactlyInAnyOrder("[GET] /v1/guest/assets", "[GET] /v1/guest/pairs",
      "[GET] /v1/guest/limits", "[GET] /v1/guest/estimates", "[POST] /v1/guest/exchanges",
      "[GET] /v1/guest/exchanges/{exchangeId}", "[POST] /v1/guest/exchanges/{exchangeId}/refund-address",
      "[POST] /v1/guest/exchanges/{exchangeId}/approval",
      "[GET] /ops/v1/creation-pauses", "[POST] /ops/v1/creation-pauses/pause",
      "[POST] /ops/v1/creation-pauses/resume", "[GET] /ops/v1/operator-actions", "[GET] /ops/v1/exchanges",
      "[GET] /ops/v1/exchanges/{exchangeId}", "[GET] /ops/v1/exchanges/{exchangeId}/postings",
      "[GET] /ops/v1/exchanges/{exchangeId}/compliance-record",
      "[POST] /ops/v1/exchanges/{exchangeId}/refund-address", "[POST] /ops/v1/exchanges/{exchangeId}/action-link",
      "[POST] /ops/v1/exchanges/{exchangeId}/review-decision", "[POST] /ops/v1/exchanges/{exchangeId}/kyc-documents",
      "[POST] /ops/v1/exchanges/{exchangeId}/recovery", "[POST] /ops/v1/exchanges/{exchangeId}/held-refund-address",
      "[GET] /ops/v1/unassigned-deposits",
      "[POST] /ops/v1/unassigned-deposits/{unassignedDepositId}/return",
      "[POST] /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry",
      "[GET] /ops/v1/write-offs", "[POST] /ops/v1/write-offs/{writeOffId}/approval",
      "[POST] /ops/v1/write-offs/{writeOffId}/rejection", "[POST] /ops/v1/write-offs/{writeOffId}/posting-retry",
      "[POST] /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/return",
      "[POST] /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/close",
      "[POST] /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/retry",
      "[POST] /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/review-decision",
      "[POST] /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/re-screen",
      "[POST] /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/report");
  }

  @Test
  void shouldPinTheAdmittedLists() {
    // when
    var admitted = List.of(SecurityConfiguration.PUBLIC_ROUTES, SecurityConfiguration.INTERNAL_ROUTES,
      SecurityConfiguration.OPS_ROUTES);

    // then
    assertThat(admitted).isEqualTo(List.of(List.of("/v1/guest/**"), List.of("/internal/v1/**"),
      List.of("/ops/v1/**")));
  }

  @Test
  void shouldAnswerAGuestRouteWithoutACredential() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("side", "SEND").param("amount", "0.5")).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/estimates", "/v1/guestx/estimates", "/v2/guest/estimates",
    "/guest/estimates", "/webhooks/bitgo/transfers", "/internal/estimates", "/", "/error", "/actuator",
    "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness", "/actuator/info",
    "/actuator/prometheus", "/v3/api-docs"})
  void shouldRefuseAPathOutsideTheAdmittedListsWithoutAskingTheVenue(String path) throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = mockMvc.perform(get(path).param("send", "BTC").param("receive", "ETH").param("side", "SEND")
      .param("amount", "0.5")).andReturn();

    // then
    assertNotAdmitted(result);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAWebhookCall() throws Exception {
    // when
    var result = mockMvc.perform(post("/webhooks/bitgo/transfers").content("{}")).andReturn();

    // then
    assertNotAdmitted(result);
  }

  @Test
  void shouldAnswerNotFoundForAnUnmappedInternalPath() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/quotes")).andReturn();

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.ROUTE_NOT_FOUND, "No static resource internal/v1/quotes.");
  }

  @Test
  void shouldAnswerMethodNotAllowedForAWrongMethodOnAGuestRoute() throws Exception {
    // when
    var result = mockMvc.perform(post("/v1/guest/estimates")).andReturn();

    // then
    assertApiError(result, HttpStatus.METHOD_NOT_ALLOWED, ErrorCodes.METHOD_NOT_ALLOWED,
      "Method 'POST' is not supported.");
  }

  @Nested
  class OpsRoutes {

    @Test
    void shouldAdmitAnOperatorsKey() throws Exception {
      // when
      var result = mockMvc.perform(get(OPS_LIST).header(HttpHeaders.AUTHORIZATION, bearer(BOB_KEY))).andReturn();

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ops/v1/unassigned-deposits",
      "/ops/v1/unassigned-deposits/0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/return",
      "/ops/v1/unassigned-deposits/0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/posting-retry"})
    void shouldRefuseTheUnassignedDepositRoutesWithoutAKey(String path) throws Exception {
      // when
      var result = mockMvc.perform(path.endsWith("/unassigned-deposits") ? get(path) : post(path)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ops/v1/write-offs",
      "/ops/v1/write-offs/0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/approval",
      "/ops/v1/write-offs/0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/rejection",
      "/ops/v1/write-offs/0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/posting-retry"})
    void shouldRefuseTheWriteOffRoutesWithoutAKey(String path) throws Exception {
      // when
      var result = mockMvc.perform(path.endsWith("/write-offs") ? get(path) : post(path)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"return", "close", "retry"})
    void shouldRefuseTheExtraDepositRoutesWithoutAKey(String action) throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90/extra-deposits/"
        + "0b6f3f0e-7c1d-4b8e-9a2f-3c4d5e6f7a8b/" + action)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @Test
    void shouldRefuseAnOpsRouteWithoutAKey() throws Exception {
      // when
      var result = mockMvc.perform(get(OPS_LIST)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer " + UNKNOWN_KEY, "Bearer ", "Bearer", ALICE_KEY, "Basic b3BzLWFsaWNlOnNlY3JldA==",
      "bearer " + ALICE_KEY, "Bearer " + ALICE_KEY_HASH})
    void shouldRefuseAnUnknownOrMalformedKeyAsIfThereWereNone(String authorization) throws Exception {
      // when
      var result = mockMvc.perform(get(OPS_LIST).header(HttpHeaders.AUTHORIZATION, authorization)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ops/v2/creation-pauses", "/ops/creation-pauses", "/v1/creation-pauses",
      "/internal/creation-pauses", "/actuator/health", "/", "/error"})
    void shouldRefuseAValidKeyOutsideTheOpsRoutes(String path) throws Exception {
      // when
      var result = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ops/v1/unmapped", "/ops/v1"})
    void shouldAnswerNotFoundForAnUnmappedOpsPathWithAKey(String path) throws Exception {
      // when
      var result = mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.ROUTE_NOT_FOUND,
        "No static resource %s.".formatted(path.substring(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ops/v1/unmapped", "/ops/v1"})
    void shouldRefuseAnUnmappedOpsPathWithoutAKey(String path) throws Exception {
      // when
      var result = mockMvc.perform(get(path)).andReturn();

      // then
      assertNotAdmitted(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer " + ALICE_KEY, "Bearer " + UNKNOWN_KEY, "Basic b3BzLWFsaWNlOnNlY3JldA==", "junk"})
    void shouldServeAGuestRouteWhateverAuthorizationItCarries(String authorization) throws Exception {
      // when
      var result = mockMvc.perform(get("/v1/guest/assets").header(HttpHeaders.AUTHORIZATION, authorization))
        .andReturn();

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }
  }

  private void assertNotAdmitted(MvcResult result) throws Exception {
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }
}
