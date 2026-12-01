package com.cryptoswap.custody.test;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static lombok.AccessLevel.PRIVATE;

import com.github.tomakehurst.wiremock.WireMockServer;
import lombok.NoArgsConstructor;

// One WireMock server per test JVM on a dynamic port (ADR-0016). It is started on first use
// and never stopped by a test class, so a cached Spring context keeps a URL that still works.
@NoArgsConstructor(access = PRIVATE)
public final class WireMockHolder {

  private static final WireMockServer SERVER = start();

  public static WireMockServer server() {
    return SERVER;
  }

  public static String baseUrl() {
    return SERVER.baseUrl();
  }

  private static WireMockServer start() {
    var server = new WireMockServer(wireMockConfig().dynamicPort());
    server.start();
    return server;
  }
}
