package com.cryptoswap.exchange.application.config;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// The topics the service consumes (inbound, by consumer name) and publishes to (outbound, by the simple name of the
// contract class). Every route is Kafka (ADR-0014). A consumed topic's dead-letter topic is its name with
// DEAD_LETTER_SUFFIX, as custody-service names it (CustodyTopics).
@Validated
@ConfigurationProperties("application.event-routing")
public record EventRouting(
  Map<String, @NotBlank String> inbound,
  Map<String, @Valid Route> outbound) {

  public static final String DEAD_LETTER_SUFFIX = "-dlq";

  public EventRouting {
    inbound = Map.copyOf(inbound);
    outbound = Map.copyOf(outbound);
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for %s".formatted(type.getName()));
    }
    return route;
  }

  public enum Channel {
    KAFKA
  }

  public record Route(@NotNull Channel channel, @NotBlank String destination) {
  }
}
