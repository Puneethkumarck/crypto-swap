package com.cryptoswap.compliance.application.config;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.application.controller.ErrorCodes;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.test.RestControllerAbstractTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

// ADR-0017: the internal route answers with no credential, and a path outside the admitted lists,
// the actuator among them (ADR-0018), is refused before it reaches a controller.
class RouteAdmissionIntegrationTest extends RestControllerAbstractTest {

  private static final String INTERNAL_PATH = "/internal/v1/screenings/recipient-address";

  private final RequestMappingHandlerMapping handlerMapping;
  private final ComplianceRecordRepository complianceRecord;

  @Autowired
  RouteAdmissionIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
    ComplianceRecordRepository complianceRecord) {
    super(objectMapper, mockMvc);
    this.handlerMapping = handlerMapping;
    this.complianceRecord = complianceRecord;
  }

  @Test
  void shouldServeEveryOwnControllerRouteUnderTheInternalPrefix() {
    // when
    var actual = new ArrayList<String>();
    handlerMapping.getHandlerMethods().forEach((info, handler) -> {
      if (handler.getBeanType().getPackageName().startsWith("com.cryptoswap.")) {
        info.getPatternValues().forEach(path -> actual.add(info.getMethodsCondition().getMethods() + " " + path));
      }
    });

    // then
    assertThat(actual).containsExactlyInAnyOrder("[POST] " + INTERNAL_PATH,
      "[GET] /internal/v1/compliance-records/{exchangeId}",
      "[POST] /internal/v1/compliance-records/{exchangeId}/review-decisions",
      "[POST] /internal/v1/compliance-records/{exchangeId}/kyc-documents");
  }

  @Test
  void shouldAnswerTheInternalRouteWithoutACredential() throws Exception {
    // given
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(false, "LOW"));

    // when
    var result = mockMvc.perform(post(INTERNAL_PATH).contentType(MediaType.APPLICATION_JSON)
      .content(body(UUID.randomUUID()))).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "/v1/screenings/recipient-address",
    "/internal",
    "/internal/screenings/recipient-address",
    "/internalx/v1/screenings/recipient-address",
    "/internal/v10/screenings/recipient-address",
    "/internal/v2/screenings/recipient-address",
    "/v1/guest/estimates",
    "/webhooks/vendor/events"})
  void shouldRefuseAScreeningOutsideTheAdmittedLists(String path) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body(exchangeId)))
      .andReturn();

    // then
    assertNotAdmitted(result);
    diditStubs.verifyNoWalletScreeningCalls();
    assertThat(complianceRecord.findByExchangeId(exchangeId)).isEmpty();
  }

  // The actuator answers only on the management port (ADR-0018), so on the application port it is
  // refused like any other unlisted path.
  @ParameterizedTest
  @ValueSource(strings = {"/", "/error", "/actuator", "/actuator/health", "/actuator/health/liveness",
    "/actuator/health/readiness", "/actuator/info", "/actuator/env", "/actuator/prometheus"})
  void shouldRefuseAReadOutsideTheAdmittedLists(String path) throws Exception {
    // when
    var result = mockMvc.perform(get(path)).andReturn();

    // then
    assertNotAdmitted(result);
  }

  private String body(UUID exchangeId) {
    return objectMapper.writeValueAsString(recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .asset(Asset.ETH).build());
  }

  private void assertNotAdmitted(MvcResult result) throws Exception {
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }
}
