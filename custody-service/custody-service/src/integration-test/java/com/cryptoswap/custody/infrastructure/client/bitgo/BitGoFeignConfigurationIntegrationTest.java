package com.cryptoswap.custody.infrastructure.client.bitgo;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.test.FullContextIntegrationTest;
import feign.Client;
import feign.http2client.Http2Client;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.openfeign.FeignClientFactory;

// The BitGo client runs on the JDK HTTP client, which sends a POST once. Feign's default client
// sends a request again by itself when the connection ends without an answer, unless it streamed
// the body; nothing pins that it does. DeadlineClient around it bounds the answer's body.
class BitGoFeignConfigurationIntegrationTest extends FullContextIntegrationTest {

  private final FeignClientFactory feignClients;

  @Autowired
  BitGoFeignConfigurationIntegrationTest(ObjectMapper objectMapper, FeignClientFactory feignClients) {
    super(objectMapper);
    this.feignClients = feignClients;
  }

  @Test
  void shouldRunTheBitGoClientOnTheJdkHttpClientWithinADeadline() {
    // when
    var actual = feignClients.getInstance("bitgo", Client.class);

    // then
    assertThat(actual).isInstanceOf(DeadlineClient.class)
      .extracting("delegate").isInstanceOf(Http2Client.class);
  }
}
