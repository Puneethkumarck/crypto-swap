package com.cryptoswap.venue.client.test;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static lombok.AccessLevel.PRIVATE;

import com.github.tomakehurst.wiremock.WireMockServer;
import lombok.NoArgsConstructor;

// One WireMock server per test JVM, on a port chosen at start-up (ADR-0016). It lives as long as
// the cached Spring contexts that point at it, so no test stops it.
@NoArgsConstructor(access = PRIVATE)
public final class WireMockHolder {

  private static final WireMockServer SERVER = start();

  public static WireMockServer server() {
    return SERVER;
  }

  private static WireMockServer start() {
    var server = new WireMockServer(wireMockConfig().dynamicPort());
    server.start();
    return server;
  }
}
