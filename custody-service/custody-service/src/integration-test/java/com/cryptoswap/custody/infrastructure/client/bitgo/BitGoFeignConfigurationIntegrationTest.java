package com.cryptoswap.custody.infrastructure.client.bitgo;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.test.FullContextIntegrationTest;
import feign.Client;
import feign.http2client.Http2Client;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.openfeign.FeignClientFactory;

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
