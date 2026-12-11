package com.cryptoswap.exchange.test.stubs.compliance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

public class ComplianceReviewStubs {

  private static final String KEY_HEADER = "Idempotency-Key";
  private static final Instant SOME_RECORDED_AT = Instant.parse("2026-12-08T10:00:00Z");

  private final ObjectMapper objectMapper;
  private final WireMockServer server;

  ComplianceReviewStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
  }

  static String reviewPath(UUID exchangeId) {
    return "/internal/v1/compliance-records/" + exchangeId + "/review-decisions";
  }

  static String kycPath(UUID exchangeId) {
    return "/internal/v1/compliance-records/" + exchangeId + "/kyc-documents";
  }

  public void recordsReview(UUID exchangeId, String key, ReviewDecisionRequest request) {
    answersReview(exchangeId, key, request, exchangeId);
  }

  public void answersReview(UUID exchangeId, String key, ReviewDecisionRequest request, UUID answeredExchangeId) {
    server.stubFor(review(exchangeId).withHeader(KEY_HEADER, equalTo(key))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)))
      .willReturn(okJson(objectMapper.writeValueAsString(new ReviewDecisionResponse(answeredExchangeId, key,
        request.outcome(), request.operator(), SOME_RECORDED_AT, request.depositReference())))));
  }

  public void refusesReview(UUID exchangeId, int status, Object error) {
    server.stubFor(review(exchangeId).willReturn(json(status, objectMapper.writeValueAsString(error))));
  }

  public int reviewCalls(UUID exchangeId) {
    return server.findAll(postRequestedFor(urlPathEqualTo(reviewPath(exchangeId)))).size();
  }

  public void linksKyc(UUID exchangeId, String key, KycDocumentLinkRequest request) {
    server.stubFor(kyc(exchangeId).withHeader(KEY_HEADER, equalTo(key))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)))
      .willReturn(okJson(objectMapper.writeValueAsString(new KycDocumentLinkResponse(exchangeId, key,
        request.documentReference(), request.operator(), SOME_RECORDED_AT)))));
  }

  public void refusesKyc(UUID exchangeId, int status, Object error) {
    server.stubFor(kyc(exchangeId).willReturn(json(status, objectMapper.writeValueAsString(error))));
  }

  public int kycCalls(UUID exchangeId) {
    return server.findAll(postRequestedFor(urlPathEqualTo(kycPath(exchangeId)))).size();
  }

  private static MappingBuilder review(UUID exchangeId) {
    return post(urlPathEqualTo(reviewPath(exchangeId))).withHeader("Authorization", absent());
  }

  private static MappingBuilder kyc(UUID exchangeId) {
    return post(urlPathEqualTo(kycPath(exchangeId))).withHeader("Authorization", absent());
  }

  private static ResponseDefinitionBuilder json(int status, String body) {
    return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body);
  }
}
