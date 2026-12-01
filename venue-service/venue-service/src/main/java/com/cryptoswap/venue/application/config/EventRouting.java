package com.cryptoswap.venue.application.config;

import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

// Where each outbound contract goes, keyed by the contract's simple class name. v1 sends only on
// Kafka (ADR-0014).
@ConfigurationProperties("application.event-routing")
public record EventRouting(Map<String, Route> outbound) {

  public enum Channel {
    KAFKA
  }

  public record Route(Channel channel, String destination) {
  }

  public EventRouting(@Nullable Map<String, Route> outbound) {
    this.outbound = outbound == null ? Map.of() : Map.copyOf(outbound);
  }

  public Route outputFor(Class<?> type) {
    var route = outbound.get(type.getSimpleName());
    if (route == null) {
      throw new IllegalArgumentException("No outbound route for " + type.getSimpleName());
    }
    return Objects.requireNonNull(route);
  }
}
