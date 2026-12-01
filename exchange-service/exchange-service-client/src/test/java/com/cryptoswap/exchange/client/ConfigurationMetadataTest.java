package com.cryptoswap.exchange.client;

import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.Objects;
import org.junit.jupiter.api.Test;

// A consuming service's IDE completes and documents the one property the client reads.
class ConfigurationMetadataTest {

  @Test
  void shouldDescribeTheBaseUrlProperty() throws IOException {
    // given
    JsonNode metadata;
    try (var json = Objects.requireNonNull(
      getClass().getClassLoader().getResourceAsStream("META-INF/spring-configuration-metadata.json"))) {
      metadata = JsonMapper.builder().build().readTree(json);
    }

    // when
    var names = metadata.get("properties").valueStream().map(property -> property.get("name").asString()).toList();

    // then
    assertThat(names).containsExactly("application.clients.exchange-service.url");
  }
}
