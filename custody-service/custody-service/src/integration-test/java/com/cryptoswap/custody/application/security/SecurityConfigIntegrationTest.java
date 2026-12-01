package com.cryptoswap.custody.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class SecurityConfigIntegrationTest extends RestControllerAbstractTest {

  @Autowired
  SecurityConfigIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/prometheus", "/v1/guest/anything", "/internal/v2/anything",
    "/internal/anything", "/webhooks/other/transfers", "/webhooks", "/"})
  void shouldRefuseEveryPathOutsideBothListsWithoutCallingAHandler(String path) throws Exception {
    // when
    var read = mockMvc.perform(get(path)).andReturn();
    var write = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn();

    // then
    assertThat(List.of(read.getResponse().getStatus(), write.getResponse().getStatus())).containsExactly(403, 403);
    assertThat(read.getResponse().getContentAsString()).isEmpty();
  }

  @Test
  void shouldAdmitAStateChangingInternalCallWithoutACredential() throws Exception {
    // given
    var request = put("/internal/v1/exchanges/{exchangeId}/deposit-address", UUID.randomUUID())
      .contentType(MediaType.APPLICATION_JSON)
      .content("{}");
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of("asset", List.of("must not be null"))));

    // when
    var result = mockMvc.perform(request).andReturn();

    // then
    assertApiError(result, 400, expected);
  }

  @Test
  void shouldAdmitTheVendorsWebhookWithoutACredentialAndLeaveTheSignatureToTheRoute() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0007", "Unauthorized", "The webhook's signature is missing or not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0007", Map.of()));

    // when
    var result = mockMvc.perform(post("/webhooks/bitgo/transfers").contentType(MediaType.APPLICATION_JSON)
      .content("{}")).andReturn();

    // then
    assertApiError(result, 401, expected);
  }

  @Test
  void shouldAdmitAReadingInternalCallWithoutACredential() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/deposit-address-pools/ETH")).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void shouldAnswerAnUnknownInternalRouteWithAnApiError() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0005", "Not Found", "This route does not support the request",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0005", Map.of()));

    // when
    var result = mockMvc.perform(get("/internal/v1/no-such-route")).andReturn();

    // then
    assertApiError(result, 404, expected);
  }
}
