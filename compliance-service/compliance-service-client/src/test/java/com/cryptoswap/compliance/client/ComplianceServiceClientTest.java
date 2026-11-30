package com.cryptoswap.compliance.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ComplianceServiceClientTest {

  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());
  private static final String PATH = "/v1/screenings/recipient-address";
  private static final UUID EXCHANGE_ID = UUID.fromString("5b0c6a3e-8d0f-4f5e-9a51-2a8f6c3d7e10");
  private static final String ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  private static final String REQUEST_BODY = """
    {"exchangeId": "%s", "asset": "USDT", "address": "%s"}
    """.formatted(EXCHANGE_ID, ADDRESS);

  private ComplianceServiceClient client;

  @BeforeAll
  static void startServer() {
    SERVER.start();
  }

  @AfterAll
  static void stopServer() {
    SERVER.stop();
  }

  @BeforeEach
  void setUp() {
    SERVER.resetAll();
    client = new ComplianceServiceClient(URI.create(SERVER.baseUrl()), Map.of("X-Caller", "exchange-service"),
      Duration.ofSeconds(2));
  }

  @Test
  void shouldReturnTheDecision() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH))
      .withHeader("X-Caller", equalTo("exchange-service"))
      .withRequestBody(equalToJson(REQUEST_BODY))
      .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
        .withBody("{\"exchangeId\": \"%s\", \"decision\": \"REFUSE\"}".formatted(EXCHANGE_ID))));

    // when
    var actual = client.screenRecipientAddress(new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.USDT,
      ADDRESS));

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new ScreeningDecisionResponse(EXCHANGE_ID, Decision.REFUSE));
  }

  @Test
  void shouldThrowTheApiErrorOfARefusedCall() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(401)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-CMP-0002", "status": "UNAUTHORIZED", "message": "The caller is not admitted"}
        """)));

    // when
    var actual = catchThrowableOfType(ComplianceServiceException.class, () -> client.screenRecipientAddress(
      new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.USDT, ADDRESS)));

    // then
    assertThat(new Object[]{actual.httpStatus(), actual.error()}).usingRecursiveComparison()
      .isEqualTo(new Object[]{401, new ApiError("CSW-CMP-0002", "UNAUTHORIZED", "The caller is not admitted",
        null)});
  }

  @Test
  void shouldThrowWithoutAnApiErrorWhenTheBodyIsNotOne() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

    // when
    var actual = catchThrowableOfType(ComplianceServiceException.class, () -> client.screenRecipientAddress(
      new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.USDT, ADDRESS)));

    // then
    assertThat(new Object[]{actual.httpStatus(), actual.error(), actual.getMessage()}).usingRecursiveComparison()
      .isEqualTo(new Object[]{502, null, "compliance-service answered 502"});
  }

  @Test
  void shouldThrowWhenTheServiceCannotBeReached() {
    // given
    var stopped = new WireMockServer(wireMockConfig().dynamicPort());
    stopped.start();
    var unreachable = new ComplianceServiceClient(URI.create(stopped.baseUrl()), Map.of(), Duration.ofSeconds(2));
    stopped.stop();

    // when
    var actual = catchThrowableOfType(ComplianceServiceException.class, () -> unreachable.screenRecipientAddress(
      new RecipientAddressScreeningRequest(EXCHANGE_ID, Asset.USDT, ADDRESS)));

    // then
    assertThat(actual).hasMessage("compliance-service could not be reached");
  }
}
