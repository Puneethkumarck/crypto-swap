package com.cryptoswap.exchange.test.stubs.postmark;

import static com.cryptoswap.exchange.test.stubs.postmark.SendEmailStubDefinition.PATH;
import static com.cryptoswap.exchange.test.stubs.postmark.SendEmailStubDefinition.TEST_SERVER_TOKEN;
import static com.cryptoswap.exchange.test.stubs.postmark.SendEmailStubDefinition.TOKEN_HEADER;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;

public class PostmarkStubs {

  private final ObjectMapper objectMapper;
  private final WireMockServer server;
  private final SendEmailStubDefinition send;

  public PostmarkStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
    this.send = new SendEmailStubDefinition(objectMapper, server);
  }

  public void stubSend(PostmarkEmail email, String messageId) {
    send.respondsWith(email, PostmarkAnswer.taken(messageId));
  }

  public void stubSendError(PostmarkEmail email, int status, PostmarkAnswer answer) {
    send.respondsWithError(email, status, answer);
  }

  public void stubSendBody(PostmarkEmail email, int status, String body) {
    send.respondsWithBody(email, status, body);
  }

  public void stubSendFault(PostmarkEmail email) {
    send.respondsWithFault(email, Fault.CONNECTION_RESET_BY_PEER);
  }

  public void stubAnySend() {
    server.stubFor(post(urlPathEqualTo(PATH)).withHeader(TOKEN_HEADER, equalTo(TEST_SERVER_TOKEN))
      .willReturn(okJson(objectMapper.writeValueAsString(PostmarkAnswer.taken(UUID.randomUUID().toString())))));
  }

  public int sends(PostmarkEmail email) {
    return send.calls(email);
  }

  public void stubSendErrorMentioning(String text, int status, PostmarkAnswer answer) {
    server.stubFor(post(urlPathEqualTo(PATH)).withRequestBody(matchingJsonPath("$.TextBody", containing(text)))
      .willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json")
        .withBody(objectMapper.writeValueAsString(answer))));
  }

  public void stubUnavailableOnceMentioning(String text, String messageId) {
    var scenario = "Postmark unavailable once for " + text;
    server.stubFor(post(urlPathEqualTo(PATH)).withRequestBody(matchingJsonPath("$.TextBody", containing(text)))
      .inScenario(scenario).whenScenarioStateIs(Scenario.STARTED).willSetStateTo("recovered")
      .willReturn(aResponse().withStatus(503).withHeader("Content-Type", "application/json")
        .withBody(objectMapper.writeValueAsString(PostmarkAnswer.refused(100, "Maintenance")))));
    server.stubFor(post(urlPathEqualTo(PATH)).withRequestBody(matchingJsonPath("$.TextBody", containing(text)))
      .inScenario(scenario).whenScenarioStateIs("recovered")
      .willReturn(okJson(objectMapper.writeValueAsString(PostmarkAnswer.taken(messageId)))));
  }

  public List<PostmarkEmail> sentAbout(UUID exchangeId) {
    return server.findAll(postRequestedFor(urlPathEqualTo(PATH))).stream()
      .map(request -> objectMapper.readValue(request.getBodyAsString(), PostmarkEmail.class))
      .filter(email -> email.textBody().contains(exchangeId.toString()))
      .toList();
  }
}
