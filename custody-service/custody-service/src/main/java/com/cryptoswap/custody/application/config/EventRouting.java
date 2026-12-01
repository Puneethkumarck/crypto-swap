package com.cryptoswap.custody.application.config;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Where each event contract goes, keyed by the contract class's simple name. Every route is a
// Kafka topic: v1 uses no SQS or SNS (ADR-0014). custody-service consumes no topic yet.
@Validated
@ConfigurationProperties("application.event-routing")
public record EventRouting(Map<String, @Valid Route> outbound) {

  public EventRouting {
    outbound = Map.copyOf(outbound);
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for " + type.getSimpleName());
    }
    return route;
  }

  public enum Channel {
    KAFKA
  }

  public record Route(@NotNull Channel channel, @NotBlank String destination) {
  }
}
