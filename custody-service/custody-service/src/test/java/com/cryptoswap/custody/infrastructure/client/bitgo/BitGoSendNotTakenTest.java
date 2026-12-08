package com.cryptoswap.custody.infrastructure.client.bitgo;

import static org.assertj.core.api.Assertions.assertThat;

import feign.Request;
import feign.RetryableException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class BitGoSendNotTakenTest {

  private static final Request SEND = Request.create(Request.HttpMethod.POST,
    "http://bitgo.invalid/api/v2/eth/wallet/w/sendcoins", Map.of(), null, StandardCharsets.UTF_8, null);

  @ParameterizedTest
  @MethodSource("failures")
  void shouldTellAFailureBeforeBitGoReadTheSendFromOneAfter(IOException cause, boolean notTaken) {
    // given
    var failure = new RetryableException(-1, cause.getMessage(), Request.HttpMethod.POST, cause, SEND);

    // when
    var actual = BitGoWalletAdapter.isNotTaken(failure);

    // then
    assertThat(actual).isEqualTo(notTaken);
  }

  private static Stream<Arguments> failures() {
    return Stream.of(
      Arguments.of(new ConnectException("Connection refused"), true),
      Arguments.of(new UnknownHostException("bitgo.invalid"), true),
      Arguments.of(new NoRouteToHostException("no route"), true),
      Arguments.of(new SocketTimeoutException("Read timed out"), false),
      Arguments.of(new HttpTimeoutException("request timed out"), false),
      Arguments.of(new HttpConnectTimeoutException("HTTP connect timed out"), false),
      Arguments.of(new IOException("Connection reset"), false));
  }
}
